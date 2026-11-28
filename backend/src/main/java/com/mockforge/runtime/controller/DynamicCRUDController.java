package com.mockforge.runtime.controller;

import com.mockforge.runtime.SnapshotRegistry;
import com.mockforge.runtime.model.RuntimeSnapshot;
import com.mockforge.runtime.query.QueryParser;
import com.mockforge.runtime.storage.DataStore;
import com.mockforge.runtime.storage.DataStoreFactory;
import com.mockforge.runtime.storage.QueryOptions;
import com.mockforge.runtime.validation.RecordValidator;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Dynamic CRUD controller that handles all API requests based on active runtime snapshots.
 * Routes: {basePath}/{resourceSlug} and {basePath}/{resourceSlug}/{id}
 */
@RestController
@RequiredArgsConstructor
@Slf4j
public class DynamicCRUDController {

    private final SnapshotRegistry snapshotRegistry;
    private final DataStoreFactory dataStoreFactory;
    private final QueryParser queryParser;
    private final RecordValidator recordValidator;

    private record RouteTarget(
            RuntimeSnapshot snapshot,
            RuntimeSnapshot.ResourceRuntime resource,
            String recordId
    ) {}

    /**
     * Handle GET requests for collections or single items.
     * Examples:
     * - GET /api/users?page=1&limit=20&filter=age:gte:18
     * - GET /api/users/rec_123
     */
    @GetMapping("/**")
    public ResponseEntity<?> handleGet(
            HttpServletRequest request,
            @RequestParam MultiValueMap<String, String> params) {

        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        RouteResolution resolution = resolveRoute(path);
        if (resolution.errorResponse() != null) {
            return resolution.errorResponse();
        }

        RouteTarget target = resolution.target();
        DataStore dataStore = dataStoreFactory.getDataStore(target.snapshot().getStorageMode());

        if (target.recordId() != null) {
            log.debug("GET single: path={}, id={}", path, target.recordId());
            return dataStore.findById(target.resource().getId(), target.recordId())
                    .<ResponseEntity<?>>map(ResponseEntity::ok)
                    .orElseGet(() -> notFound("Record not found: " + target.recordId()));
        }

        log.debug("GET collection: path={}", path);
        QueryOptions queryOptions = queryParser.parse(params);
        List<Map<String, Object>> records = dataStore.findAll(target.resource().getId(), queryOptions);
        long total = dataStore.count(target.resource().getId(), queryOptions.getFilters());

        Map<String, Object> response = new HashMap<>();
        response.put("data", records);
        response.put("page", queryOptions.getPage());
        response.put("limit", queryOptions.getLimit());
        response.put("total", total);

        return ResponseEntity.ok(response);
    }

    /**
     * Handle POST requests to create new records.
     * Example: POST /api/users {"name": "John", "email": "john@example.com"}
     */
    @PostMapping("/**")
    public ResponseEntity<?> createRecord(
            HttpServletRequest request,
            @RequestBody(required = false) Map<String, Object> data) {

        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        RouteResolution resolution = resolveRoute(path);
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
     * Example: PUT /api/users/rec_123 {"name": "Jane", "email": "jane@example.com"}
     */
    @PutMapping("/**")
    public ResponseEntity<?> updateRecord(
            HttpServletRequest request,
            @RequestBody(required = false) Map<String, Object> data) {

        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        RouteResolution resolution = resolveRoute(path);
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
     * Example: PATCH /api/users/rec_123 {"name": "Jane"}
     */
    @PatchMapping("/**")
    public ResponseEntity<?> patchRecord(
            HttpServletRequest request,
            @RequestBody(required = false) Map<String, Object> data) {

        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        RouteResolution resolution = resolveRoute(path);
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
     * Example: DELETE /api/users/rec_123
     */
    @DeleteMapping("/**")
    public ResponseEntity<?> deleteRecord(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (isReservedPath(path)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        RouteResolution resolution = resolveRoute(path);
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

    private boolean isReservedPath(String path) {
        return path.startsWith("/_mockforge");
    }

    private record RouteResolution(RouteTarget target, ResponseEntity<?> errorResponse) {}

    private RouteResolution resolveRoute(String path) {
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
        if (segments.length > 2) {
            return new RouteResolution(null, notFound("Unsupported route path: " + path));
        }

        String resourceSlug = segments[0];
        RuntimeSnapshot.ResourceRuntime resource = snapshot.getResource(resourceSlug);
        if (resource == null) {
            return new RouteResolution(null, notFound("Resource not found: " + resourceSlug));
        }

        String recordId = segments.length == 2 ? segments[1] : null;
        return new RouteResolution(new RouteTarget(snapshot, resource, recordId), null);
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
