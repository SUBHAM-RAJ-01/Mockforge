package com.mockforge.resource.controller;

import com.mockforge.project.domain.Project;
import com.mockforge.project.repository.ProjectRepository;
import com.mockforge.resource.domain.Resource;
import com.mockforge.resource.repository.ResourceRepository;
import com.mockforge.resource.service.MockDataGenerator;
import com.mockforge.runtime.compiler.SnapshotCompiler;
import com.mockforge.runtime.model.RuntimeSnapshot;
import com.mockforge.runtime.query.QueryParser;
import com.mockforge.runtime.storage.DataStore;
import com.mockforge.runtime.storage.DataStoreFactory;
import com.mockforge.runtime.storage.QueryOptions;
import com.mockforge.runtime.validation.RecordValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Management API for managing mock records directly from the Dashboard UI.
 * Base path: /_mockforge/v1/resources/{resourceId}/records
 */
@RestController
@RequestMapping("/_mockforge/v1/resources/{resourceId}/records")
@RequiredArgsConstructor
public class ResourceRecordController {

    private final ResourceRepository resourceRepository;
    private final ProjectRepository projectRepository;
    private final DataStoreFactory dataStoreFactory;
    private final QueryParser queryParser;
    private final RecordValidator recordValidator;
    private final SnapshotCompiler snapshotCompiler;
    private final MockDataGenerator mockDataGenerator;

    private record Context(RuntimeSnapshot.ResourceRuntime resource, DataStore dataStore) {}

    private Optional<Context> loadContext(String resourceId) {
        return resourceRepository.findById(resourceId).flatMap(resource ->
                projectRepository.findById(resource.getProjectId()).map(project -> {
                    RuntimeSnapshot snapshot = snapshotCompiler.compile(project, List.of(resource));
                    RuntimeSnapshot.ResourceRuntime runtime = snapshot.getResource(resource.getSlug());
                    DataStore store = dataStoreFactory.getDataStore(project.getStorageMode());
                    return new Context(runtime, store);
                })
        );
    }

    @GetMapping
    public ResponseEntity<?> listRecords(
            @PathVariable String resourceId,
            @RequestParam MultiValueMap<String, String> params) {
        Optional<Context> ctxOpt = loadContext(resourceId);
        if (ctxOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Context ctx = ctxOpt.get();
        QueryOptions options = queryParser.parse(params);
        List<Map<String, Object>> data = ctx.dataStore().findAll(resourceId, options);
        long total = ctx.dataStore().count(resourceId, options.getFilters());
        int limit = Math.max(1, options.getLimit());
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / limit);

        Map<String, Object> response = new HashMap<>();
        response.put("data", data);
        response.put("page", options.getPage());
        response.put("limit", limit);
        response.put("total", total);
        response.put("totalPages", totalPages);
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<?> createRecord(
            @PathVariable String resourceId,
            @RequestBody(required = false) Map<String, Object> body) {
        Optional<Context> ctxOpt = loadContext(resourceId);
        if (ctxOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Context ctx = ctxOpt.get();
        RecordValidator.ValidationResult validation =
                recordValidator.validateForWrite(ctx.resource(), body, ctx.dataStore(), null);
        if (!validation.valid()) {
            return validationError(validation);
        }
        Map<String, Object> created = ctx.dataStore().create(resourceId, validation.sanitizedData());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{recordId}")
    public ResponseEntity<?> updateRecord(
            @PathVariable String resourceId,
            @PathVariable String recordId,
            @RequestBody(required = false) Map<String, Object> body) {
        Optional<Context> ctxOpt = loadContext(resourceId);
        if (ctxOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Context ctx = ctxOpt.get();
        if (!ctx.dataStore().exists(resourceId, recordId)) {
            return ResponseEntity.notFound().build();
        }
        RecordValidator.ValidationResult validation =
                recordValidator.validateForWrite(ctx.resource(), body, ctx.dataStore(), recordId);
        if (!validation.valid()) {
            return validationError(validation);
        }
        return ctx.dataStore().update(resourceId, recordId, validation.sanitizedData())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generateRecords(
            @PathVariable String resourceId,
            @RequestBody(required = false) Map<String, Object> body) {
        Optional<Context> ctxOpt = loadContext(resourceId);
        if (ctxOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        int count = 10;
        Long seed = null;
        if (body != null) {
            if (body.get("count") instanceof Number n) {
                count = Math.min(Math.max(1, n.intValue()), 500);
            }
            if (body.get("seed") instanceof Number s) {
                seed = s.longValue();
            }
        }
        Context ctx = ctxOpt.get();
        List<Map<String, Object>> generated = mockDataGenerator.generate(ctx.resource(), count, seed);
        List<Map<String, Object>> created = new java.util.ArrayList<>(generated.size());
        for (Map<String, Object> row : generated) {
            RecordValidator.ValidationResult validation =
                    recordValidator.validateForWrite(ctx.resource(), row, ctx.dataStore(), null);
            if (validation.valid()) {
                created.add(ctx.dataStore().create(resourceId, validation.sanitizedData()));
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("created", created.size(), "records", created));
    }

    @PostMapping("/bulk")
    public ResponseEntity<?> bulkImport(
            @PathVariable String resourceId,
            @RequestBody List<Map<String, Object>> rows) {
        Optional<Context> ctxOpt = loadContext(resourceId);
        if (ctxOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Context ctx = ctxOpt.get();
        List<Map<String, Object>> created = new java.util.ArrayList<>();
        for (Map<String, Object> row : rows) {
            RecordValidator.ValidationResult validation =
                    recordValidator.validateForWrite(ctx.resource(), row, ctx.dataStore(), null);
            if (!validation.valid()) {
                return validationError(validation);
            }
            created.add(ctx.dataStore().create(resourceId, validation.sanitizedData()));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("created", created.size(), "records", created));
    }

    @DeleteMapping
    public ResponseEntity<?> clearAllRecords(@PathVariable String resourceId) {
        Optional<Context> ctxOpt = loadContext(resourceId);
        if (ctxOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        int deleted = ctxOpt.get().dataStore().deleteAll(resourceId);
        return ResponseEntity.ok(Map.of("deleted", deleted));
    }

    @DeleteMapping("/{recordId}")
    public ResponseEntity<?> deleteRecord(
            @PathVariable String resourceId,
            @PathVariable String recordId) {
        Optional<Context> ctxOpt = loadContext(resourceId);
        if (ctxOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        boolean deleted = ctxOpt.get().dataStore().delete(resourceId, recordId);
        return deleted ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    private ResponseEntity<?> validationError(RecordValidator.ValidationResult validation) {
        HttpStatus status = validation.conflict() ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of(
                "error", validation.conflict() ? "Conflict" : "Validation failed",
                "details", validation.errors()
        ));
    }
}
