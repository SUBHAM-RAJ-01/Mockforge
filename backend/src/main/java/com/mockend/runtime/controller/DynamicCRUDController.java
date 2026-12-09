package com.mockend.runtime.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mockend.inspector.service.RequestLogService;
import com.mockend.relationship.domain.RelationType;
import com.mockend.runtime.SnapshotRegistry;
import com.mockend.runtime.handler.CustomResponseHandler;
import com.mockend.runtime.model.RuntimeSnapshot;
import com.mockend.runtime.query.QueryParser;
import com.mockend.runtime.simulation.SimulationEngine;
import com.mockend.runtime.storage.DataStore;
import com.mockend.runtime.storage.DataStoreFactory;
import com.mockend.runtime.storage.QueryOptions;
import com.mockend.runtime.validation.RecordValidator;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Dynamic CRUD controller that handles all API requests based on active runtime snapshots.
 * Routes:
 * - {basePath}/{resourceSlug}
 * - {basePath}/{resourceSlug}/{id}
 * - {basePath}/{sourceSlug}/{id}/{targetSlug} (nested relationship GET)
 */
@RestController
@RequiredArgsConstructor
@Slf4j
public class DynamicCRUDController {

    private final SnapshotRegistry snapshotRegistry;
    private final DataStoreFactory dataStoreFactory;
    private final QueryParser queryParser;
    private final RecordValidator recordValidator;
    private final ResourceLoader resourceLoader;
    private final CustomResponseHandler customResponseHandler;
    private final SimulationEngine simulationEngine;
    private final RequestLogService requestLogService;
    private final ObjectMapper objectMapper;

    private record RouteTarget(
            RuntimeSnapshot snapshot,
            RuntimeSnapshot.ResourceRuntime resource,
            String recordId,
            String nestedSlug
    ) {}

    /**
     * Handle GET requests for collections, single items, or nested relationship collections.
     */
    @GetMapping("/**")
    public ResponseEntity<?> handleGet(
            HttpServletRequest request,
            @RequestParam MultiValueMap<String, String> params) {
        long startNanos = System.nanoTime();
        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        if (snapshotRegistry.findByBasePath(path).isEmpty()) {
            ResponseEntity<?> staticResponse = tryServeStaticOrSpa(path);
            if (staticResponse != null) {
                return staticResponse;
            }
        }
        return logAndReturn(path, request, null, startNanos, executeGet(path, request, params));
    }

    private ResponseEntity<?> executeGet(
            String path,
            HttpServletRequest request,
            MultiValueMap<String, String> params) {

        ResponseEntity<?> authError = checkAuth(path, request);
        if (authError != null) {
            return authError;
        }

        SimulationEngine.SimulationOutcome simOutcome = evaluateSimulation(path, request);
        if (simOutcome.shortCircuitResponse() != null) {
            return simOutcome.shortCircuitResponse();
        }

        ResponseEntity<?> customResponse = tryCustomEndpoint("GET", path, request, null);
        if (customResponse != null) {
            return customResponse;
        }

        RouteResolution resolution = resolveRoute(path, true);
        if (resolution.errorResponse() != null) {
            return resolution.errorResponse();
        }

        RouteTarget target = resolution.target();
        DataStore dataStore = dataStoreFactory.getDataStore(target.snapshot().getStorageMode());
        QueryOptions queryOptions = queryParser.parse(params);

        // Nested relationship route: /{sourceSlug}/{id}/{targetSlug}
        if (target.nestedSlug() != null) {
            if (simOutcome.emptyCollection()) {
                return ResponseEntity.ok(buildPaginatedResponse(List.of(), queryOptions, 0));
            }
            return handleNestedGet(target, dataStore, queryOptions);
        }

        // Single record route: /{slug}/{id}
        if (target.recordId() != null) {
            log.debug("GET single: path={}, id={}", path, target.recordId());
            Optional<Map<String, Object>> recordOpt = dataStore.findById(target.resource().getId(), target.recordId());
            if (recordOpt.isEmpty()) {
                return notFound("Record not found: " + target.recordId());
            }
            Map<String, Object> record = new HashMap<>(recordOpt.get());
            expandRelationships(target.snapshot(), target.resource(), List.of(record), queryOptions.getExpand(), dataStore);
            Optional<Long> version = dataStore.getVersion(target.resource().getId(), target.recordId());
            if (version.isPresent()) {
                return ResponseEntity.ok().eTag("\"" + version.get() + "\"").body(record);
            }
            return ResponseEntity.ok(record);
        }

        // Collection route: /{slug}
        if (simOutcome.emptyCollection()) {
            return ResponseEntity.ok(buildPaginatedResponse(List.of(), queryOptions, 0));
        }
        log.debug("GET collection: path={}", path);
        List<Map<String, Object>> records = dataStore.findAll(target.resource().getId(), queryOptions);
        expandRelationships(target.snapshot(), target.resource(), records, queryOptions.getExpand(), dataStore);
        long total = dataStore.count(target.resource().getId(), queryOptions.getFilters());

        return ResponseEntity.ok(buildPaginatedResponse(records, queryOptions, total));
    }

    private ResponseEntity<?> handleNestedGet(
            RouteTarget target,
            DataStore dataStore,
            QueryOptions queryOptions) {

        Optional<Map<String, Object>> parentOpt = dataStore.findById(target.resource().getId(), target.recordId());
        if (parentOpt.isEmpty()) {
            return notFound("Record not found: " + target.recordId());
        }

        RuntimeSnapshot snapshot = target.snapshot();
        RuntimeSnapshot.ResourceRuntime targetResource = snapshot.getResource(target.nestedSlug());
        if (targetResource == null) {
            return notFound("Resource not found: " + target.nestedSlug());
        }

        Optional<ResolvedRelation> relOpt = findRelation(snapshot, target.resource().getSlug(), target.nestedSlug());
        if (relOpt.isEmpty()) {
            return notFound("No relationship defined from '" + target.resource().getSlug()
                    + "' to '" + target.nestedSlug() + "'");
        }

        ResolvedRelation rel = relOpt.get();
        Object parentKeyValue = parentOpt.get().get(rel.parentField());
        if (parentKeyValue == null) {
            return ResponseEntity.ok(buildPaginatedResponse(List.of(), queryOptions, 0));
        }

        List<QueryOptions.Filter> combinedFilters = new ArrayList<>();
        if (queryOptions.getFilters() != null) {
            combinedFilters.addAll(queryOptions.getFilters());
        }
        combinedFilters.add(QueryOptions.Filter.builder()
                .field(rel.childField())
                .operator(QueryOptions.FilterOperator.EQ)
                .value(parentKeyValue)
                .build());

        QueryOptions nestedOptions = QueryOptions.builder()
                .page(queryOptions.getPage())
                .limit(queryOptions.getLimit())
                .filters(combinedFilters)
                .sorts(queryOptions.getSorts())
                .expand(queryOptions.getExpand())
                .build();

        List<Map<String, Object>> related = dataStore.findAll(targetResource.getId(), nestedOptions);
        expandRelationships(snapshot, targetResource, related, queryOptions.getExpand(), dataStore);
        long total = dataStore.count(targetResource.getId(), combinedFilters);

        return ResponseEntity.ok(buildPaginatedResponse(related, nestedOptions, total));
    }

    private void expandRelationships(
            RuntimeSnapshot snapshot,
            RuntimeSnapshot.ResourceRuntime sourceResource,
            List<Map<String, Object>> records,
            List<String> expandSlugs,
            DataStore dataStore) {

        if (expandSlugs == null || expandSlugs.isEmpty() || records.isEmpty()) {
            return;
        }

        for (String expandSlug : expandSlugs) {
            Optional<ResolvedRelation> relOpt = findRelation(snapshot, sourceResource.getSlug(), expandSlug);
            RuntimeSnapshot.ResourceRuntime targetResource = snapshot.getResource(expandSlug);
            if (relOpt.isEmpty() || targetResource == null) {
                continue;
            }

            ResolvedRelation rel = relOpt.get();
            for (Map<String, Object> record : records) {
                Object parentKey = record.get(rel.parentField());
                if (parentKey == null) {
                    record.put(expandSlug, rel.toOne() ? null : List.of());
                    continue;
                }

                QueryOptions lookup = QueryOptions.builder()
                        .page(1)
                        .limit(rel.toOne() ? 1 : 100)
                        .filters(List.of(QueryOptions.Filter.builder()
                                .field(rel.childField())
                                .operator(QueryOptions.FilterOperator.EQ)
                                .value(parentKey)
                                .build()))
                        .build();

                List<Map<String, Object>> matches = dataStore.findAll(targetResource.getId(), lookup);
                if (rel.toOne()) {
                    record.put(expandSlug, matches.isEmpty() ? null : matches.get(0));
                } else {
                    record.put(expandSlug, matches);
                }
            }
        }
    }

    private record ResolvedRelation(String parentField, String childField, boolean toOne) {}

    private Optional<ResolvedRelation> findRelation(
            RuntimeSnapshot snapshot,
            String parentSlug,
            String childSlug) {

        for (RuntimeSnapshot.RelationshipRuntime rel : snapshot.getRelationships()) {
            if (rel.getSourceResourceSlug().equals(parentSlug) && rel.getTargetResourceSlug().equals(childSlug)) {
                boolean toOne = rel.getRelationType() == RelationType.ONE_TO_ONE
                        || rel.getRelationType() == RelationType.MANY_TO_ONE;
                return Optional.of(new ResolvedRelation(rel.getSourceField(), rel.getTargetField(), toOne));
            }
            // Reverse traversal for MANY_TO_ONE / ONE_TO_MANY / ONE_TO_ONE
            if (rel.getTargetResourceSlug().equals(parentSlug) && rel.getSourceResourceSlug().equals(childSlug)) {
                boolean toOne = rel.getRelationType() == RelationType.ONE_TO_ONE
                        || rel.getRelationType() == RelationType.ONE_TO_MANY;
                return Optional.of(new ResolvedRelation(rel.getTargetField(), rel.getSourceField(), toOne));
            }
        }
        return Optional.empty();
    }

    /**
     * Handle POST requests to create new records.
     */
    @PostMapping("/**")
    public ResponseEntity<?> createRecord(
            HttpServletRequest request,
            @RequestBody(required = false) Map<String, Object> data) {
        long startNanos = System.nanoTime();
        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return logAndReturn(path, request, data, startNanos, executePost(path, request, data));
    }

    private ResponseEntity<?> executePost(
            String path,
            HttpServletRequest request,
            Map<String, Object> data) {

        ResponseEntity<?> authError = checkAuth(path, request);
        if (authError != null) {
            return authError;
        }

        SimulationEngine.SimulationOutcome simOutcome = evaluateSimulation(path, request);
        if (simOutcome.shortCircuitResponse() != null) {
            return simOutcome.shortCircuitResponse();
        }

        ResponseEntity<?> customResponse = tryCustomEndpoint(request.getMethod(), path, request, data);
        if (customResponse != null) {
            return customResponse;
        }

        RouteResolution resolution = resolveRoute(path, false);
        if (resolution.errorResponse() != null) {
            return resolution.errorResponse();
        }

        RouteTarget target = resolution.target();
        if (target.recordId() != null) {
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                    .body(Map.of("error", "POST is only supported on collection endpoints"));
        }

        log.debug("POST: path={}, data={}", path, data);
        DataStore dataStore = dataStoreFactory.getDataStore(target.snapshot().getStorageMode());

        RecordValidator.ValidationResult validation =
                recordValidator.validateForWrite(target.resource(), data, dataStore, null);
        if (!validation.valid()) {
            return validationErrorResponse(validation);
        }

        Map<String, Object> created = dataStore.create(target.resource().getId(), validation.sanitizedData());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Handle PUT requests to replace/update records.
     */
    @PutMapping("/**")
    public ResponseEntity<?> updateRecord(
            HttpServletRequest request,
            @RequestBody(required = false) Map<String, Object> data) {
        long startNanos = System.nanoTime();
        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return logAndReturn(path, request, data, startNanos, executePut(path, request, data));
    }

    private ResponseEntity<?> executePut(
            String path,
            HttpServletRequest request,
            Map<String, Object> data) {

        ResponseEntity<?> authError = checkAuth(path, request);
        if (authError != null) {
            return authError;
        }

        SimulationEngine.SimulationOutcome simOutcome = evaluateSimulation(path, request);
        if (simOutcome.shortCircuitResponse() != null) {
            return simOutcome.shortCircuitResponse();
        }

        ResponseEntity<?> customResponse = tryCustomEndpoint(request.getMethod(), path, request, data);
        if (customResponse != null) {
            return customResponse;
        }

        RouteResolution resolution = resolveRoute(path, false);
        if (resolution.errorResponse() != null) {
            return resolution.errorResponse();
        }

        RouteTarget target = resolution.target();
        if (target.recordId() == null) {
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                    .body(Map.of("error", "PUT requires a record ID"));
        }

        log.debug("PUT: path={}, id={}, data={}", path, target.recordId(), data);
        DataStore dataStore = dataStoreFactory.getDataStore(target.snapshot().getStorageMode());

        if (!dataStore.exists(target.resource().getId(), target.recordId())) {
            return notFound("Record not found: " + target.recordId());
        }

        ResponseEntity<?> conflict = checkIfMatchConflict(request, dataStore, target.resource().getId(), target.recordId());
        if (conflict != null) {
            return conflict;
        }

        RecordValidator.ValidationResult validation =
                recordValidator.validateForWrite(target.resource(), data, dataStore, target.recordId());
        if (!validation.valid()) {
            return validationErrorResponse(validation);
        }

        return dataStore.update(target.resource().getId(), target.recordId(), validation.sanitizedData())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> notFound("Record not found: " + target.recordId()));
    }

    /**
     * Handle PATCH requests to partially update records.
     */
    @PatchMapping("/**")
    public ResponseEntity<?> patchRecord(
            HttpServletRequest request,
            @RequestBody(required = false) Map<String, Object> data) {
        long startNanos = System.nanoTime();
        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return logAndReturn(path, request, data, startNanos, executePatch(path, request, data));
    }

    private ResponseEntity<?> executePatch(
            String path,
            HttpServletRequest request,
            Map<String, Object> data) {

        ResponseEntity<?> authError = checkAuth(path, request);
        if (authError != null) {
            return authError;
        }

        SimulationEngine.SimulationOutcome simOutcome = evaluateSimulation(path, request);
        if (simOutcome.shortCircuitResponse() != null) {
            return simOutcome.shortCircuitResponse();
        }

        ResponseEntity<?> customResponse = tryCustomEndpoint(request.getMethod(), path, request, data);
        if (customResponse != null) {
            return customResponse;
        }

        RouteResolution resolution = resolveRoute(path, false);
        if (resolution.errorResponse() != null) {
            return resolution.errorResponse();
        }

        RouteTarget target = resolution.target();
        if (target.recordId() == null) {
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                    .body(Map.of("error", "PATCH requires a record ID"));
        }

        log.debug("PATCH: path={}, id={}, data={}", path, target.recordId(), data);
        DataStore dataStore = dataStoreFactory.getDataStore(target.snapshot().getStorageMode());

        if (!dataStore.exists(target.resource().getId(), target.recordId())) {
            return notFound("Record not found: " + target.recordId());
        }

        ResponseEntity<?> conflict = checkIfMatchConflict(request, dataStore, target.resource().getId(), target.recordId());
        if (conflict != null) {
            return conflict;
        }

        RecordValidator.ValidationResult validation =
                recordValidator.validateForPatch(target.resource(), data, dataStore, target.recordId());
        if (!validation.valid()) {
            return validationErrorResponse(validation);
        }

        return dataStore.update(target.resource().getId(), target.recordId(), validation.sanitizedData())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> notFound("Record not found: " + target.recordId()));
    }

    /**
     * Handle DELETE requests.
     */
    @DeleteMapping("/**")
    public ResponseEntity<?> deleteRecord(HttpServletRequest request) {
        long startNanos = System.nanoTime();
        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return logAndReturn(path, request, null, startNanos, executeDelete(path, request));
    }

    private ResponseEntity<?> executeDelete(String path, HttpServletRequest request) {

        ResponseEntity<?> authError = checkAuth(path, request);
        if (authError != null) {
            return authError;
        }

        SimulationEngine.SimulationOutcome simOutcome = evaluateSimulation(path, request);
        if (simOutcome.shortCircuitResponse() != null) {
            return simOutcome.shortCircuitResponse();
        }

        ResponseEntity<?> customResponse = tryCustomEndpoint("DELETE", path, request, null);
        if (customResponse != null) {
            return customResponse;
        }

        RouteResolution resolution = resolveRoute(path, false);
        if (resolution.errorResponse() != null) {
            return resolution.errorResponse();
        }

        RouteTarget target = resolution.target();
        if (target.recordId() == null) {
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                    .body(Map.of("error", "DELETE requires a record ID"));
        }

        log.debug("DELETE: path={}, id={}", path, target.recordId());
        DataStore dataStore = dataStoreFactory.getDataStore(target.snapshot().getStorageMode());
        boolean deleted = dataStore.delete(target.resource().getId(), target.recordId());

        return deleted
                ? ResponseEntity.noContent().build()
                : notFound("Record not found: " + target.recordId());
    }

    private Map<String, Object> buildPaginatedResponse(
            List<Map<String, Object>> records,
            QueryOptions queryOptions,
            long total) {
        int limit = Math.max(1, queryOptions.getLimit());
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / limit);

        Map<String, Object> response = new HashMap<>();
        response.put("data", records);
        response.put("page", queryOptions.getPage());
        response.put("limit", limit);
        response.put("total", total);
        response.put("totalPages", totalPages);
        return response;
    }

    private boolean isReservedPath(String path) {
        return path.startsWith("/_mockend");
    }

    private ResponseEntity<?> tryServeStaticOrSpa(String path) {
        if (path == null || path.contains("..")) {
            return null;
        }
        String cleanPath = path.equals("/") ? "/index.html" : path;
        Resource staticFile = findStaticResource(cleanPath);
        if (staticFile != null) {
            MediaType mediaType = MediaTypeFactory.getMediaType(staticFile)
                    .orElse(MediaType.APPLICATION_OCTET_STREAM);
            return ResponseEntity.ok().contentType(mediaType).body(staticFile);
        }

        // SPA fallback for known frontend routes only (so stopped mock API routes still return 404)
        boolean isSpaRoute = path.equals("/") || path.equals("/server") || path.equals("/know-more")
                || path.equals("/projects") || path.startsWith("/projects/");
        if (isSpaRoute) {
            Resource indexHtml = findStaticResource("/index.html");
            if (indexHtml != null) {
                return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(indexHtml);
            }
        }
        return null;
    }

    private Resource findStaticResource(String relativePath) {
        String[] locations = {"file:./static", "classpath:/static"};
        for (String base : locations) {
            Resource res = resourceLoader.getResource(base + relativePath);
            if (res.exists() && res.isReadable()) {
                return res;
            }
        }
        return null;
    }

    private ResponseEntity<?> logAndReturn(
            String path,
            HttpServletRequest request,
            Map<String, Object> body,
            long startNanos,
            ResponseEntity<?> response) {
        snapshotRegistry.findByBasePath(path).ifPresent(snapshot -> {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            Map<String, String> headers = new LinkedHashMap<>();
            Enumeration<String> headerNames = request.getHeaderNames();
            while (headerNames != null && headerNames.hasMoreElements()) {
                String h = headerNames.nextElement();
                headers.put(h, request.getHeader(h));
            }
            String reqBodyStr = null;
            if (body != null && !body.isEmpty()) {
                try {
                    reqBodyStr = objectMapper.writeValueAsString(body);
                } catch (Exception ignored) {
                    reqBodyStr = body.toString();
                }
            }
            String respPreview = null;
            if (response.getBody() != null) {
                try {
                    respPreview = response.getBody() instanceof String s
                            ? s
                            : objectMapper.writeValueAsString(response.getBody());
                } catch (Exception ignored) {
                    respPreview = String.valueOf(response.getBody());
                }
            }
            String scenario = request.getHeader("X-MockEnd-Scenario");
            if (scenario == null || scenario.isBlank()) {
                scenario = snapshot.getActiveScenarioName();
            }
            requestLogService.captureAsync(
                    snapshot.getProjectId(),
                    request.getMethod(),
                    path,
                    request.getQueryString(),
                    headers,
                    reqBodyStr,
                    response.getStatusCode().value(),
                    durationMs,
                    scenario,
                    respPreview
            );
        });
        return response;
    }

    private ResponseEntity<?> checkIfMatchConflict(
            HttpServletRequest request,
            DataStore dataStore,
            String resourceId,
            String recordId) {
        String ifMatch = request.getHeader("If-Match");
        if (ifMatch == null || ifMatch.isBlank()) {
            return null;
        }
        String cleaned = ifMatch.replace("\"", "").trim();
        Optional<Long> currentOpt = dataStore.getVersion(resourceId, recordId);
        if (currentOpt.isPresent()) {
            try {
                long expected = Long.parseLong(cleaned);
                if (expected != currentOpt.get()) {
                    return ResponseEntity.status(HttpStatus.CONFLICT)
                            .body(Map.of(
                                    "error", "Conflict: record version mismatch",
                                    "expectedVersion", expected,
                                    "currentVersion", currentOpt.get()
                            ));
                }
            } catch (NumberFormatException ignored) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("error", "Conflict: invalid If-Match version header"));
            }
        }
        return null;
    }

    private ResponseEntity<?> checkAuth(String path, HttpServletRequest request) {
        Optional<RuntimeSnapshot> snapshotOpt = snapshotRegistry.findByBasePath(path);
        if (snapshotOpt.isEmpty()) {
            return null;
        }
        RuntimeSnapshot snapshot = snapshotOpt.get();
        if (!snapshot.isAuthEnabled()) {
            return null;
        }
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ") || authHeader.length() <= 7) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized: missing or invalid Bearer token"));
        }
        String providedToken = authHeader.substring(7).trim();
        if (providedToken.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized: empty Bearer token"));
        }
        String expectedToken = snapshot.getAuthToken();
        if (expectedToken != null && !expectedToken.isBlank() && !expectedToken.equals(providedToken)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized: invalid Bearer token"));
        }
        return null;
    }

    private SimulationEngine.SimulationOutcome evaluateSimulation(String path, HttpServletRequest request) {
        Optional<RuntimeSnapshot> snapshotOpt = snapshotRegistry.findByBasePath(path);
        if (snapshotOpt.isEmpty()) {
            return new SimulationEngine.SimulationOutcome(null, false);
        }
        RuntimeSnapshot snapshot = snapshotOpt.get();
        String basePath = normalizeBasePath(snapshot.getBasePath());
        String relativePath = path.substring(basePath.length());
        if (relativePath.isEmpty()) {
            relativePath = "/";
        }
        return simulationEngine.evaluate(snapshot, request, relativePath);
    }

    private ResponseEntity<?> tryCustomEndpoint(
            String method,
            String path,
            HttpServletRequest request,
            Map<String, Object> body) {
        Optional<RuntimeSnapshot> snapshotOpt = snapshotRegistry.findByBasePath(path);
        if (snapshotOpt.isEmpty()) {
            return null;
        }
        RuntimeSnapshot snapshot = snapshotOpt.get();
        String basePath = normalizeBasePath(snapshot.getBasePath());
        String relativePath = path.substring(basePath.length());
        if (relativePath.isEmpty()) {
            relativePath = "/";
        }
        Optional<RuntimeSnapshot.CustomEndpointMatch> match = snapshot.matchCustomEndpoint(method, relativePath);
        return match.map(m -> customResponseHandler.handle(m, request, body)).orElse(null);
    }

    private record RouteResolution(RouteTarget target, ResponseEntity<?> errorResponse) {}

    private RouteResolution resolveRoute(String path, boolean allowNested) {
        Optional<RuntimeSnapshot> snapshotOpt = snapshotRegistry.findByBasePath(path);
        if (snapshotOpt.isEmpty()) {
            return new RouteResolution(null, notFound("No project found for path: " + path));
        }

        RuntimeSnapshot snapshot = snapshotOpt.get();
        String basePath = normalizeBasePath(snapshot.getBasePath());
        String remainder = path.substring(basePath.length());
        if (remainder.startsWith("/")) {
            remainder = remainder.substring(1);
        }
        if (remainder.endsWith("/")) {
            remainder = remainder.substring(0, remainder.length() - 1);
        }

        if (remainder.isEmpty()) {
            return new RouteResolution(null, notFound("Resource not specified in path: " + path));
        }

        String[] segments = remainder.split("/");
        int maxSegments = allowNested ? 3 : 2;
        if (segments.length > maxSegments) {
            return new RouteResolution(null, notFound("Unsupported route path: " + path));
        }

        String resourceSlug = segments[0];
        RuntimeSnapshot.ResourceRuntime resource = snapshot.getResource(resourceSlug);
        if (resource == null) {
            return new RouteResolution(null, notFound("Resource not found: " + resourceSlug));
        }

        String recordId = segments.length >= 2 ? segments[1] : null;
        String nestedSlug = segments.length == 3 ? segments[2] : null;
        return new RouteResolution(new RouteTarget(snapshot, resource, recordId, nestedSlug), null);
    }

    private String normalizeBasePath(String basePath) {
        if (basePath == null || basePath.isEmpty()) {
            return "";
        }
        String normalized = basePath.startsWith("/") ? basePath : "/" + basePath;
        if (normalized.length() > 1 && normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private ResponseEntity<?> notFound(String message) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", message));
    }

    private ResponseEntity<?> validationErrorResponse(RecordValidator.ValidationResult validation) {
        HttpStatus status = validation.conflict() ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of(
                "error", validation.conflict() ? "Conflict" : "Validation failed",
                "details", validation.errors()
        ));
    }
}
