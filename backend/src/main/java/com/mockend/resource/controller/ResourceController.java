package com.mockend.resource.controller;

import com.mockend.resource.domain.Resource;
import com.mockend.resource.dto.CreateResourceRequest;
import com.mockend.resource.dto.ResourceResponse;
import com.mockend.resource.dto.UpdateResourceRequest;
import com.mockend.resource.service.ResourceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * REST controller for resource schema management.
 * Base path: /_mockend/v1/projects/{projectId}/resources
 */
@RestController
@RequestMapping("/_mockend/v1/projects/{projectId}/resources")
@RequiredArgsConstructor
public class ResourceController {

    private final ResourceService resourceService;

    /**
     * Create a new resource for a project.
     * POST /_mockend/v1/projects/{projectId}/resources
     */
    @PostMapping
    public ResponseEntity<?> createResource(
            @PathVariable String projectId,
            @Valid @RequestBody CreateResourceRequest request) {
        try {
            Resource resource = resourceService.createResource(projectId, request);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ResourceResponse.from(resource));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Get all resources for a project.
     * GET /_mockend/v1/projects/{projectId}/resources
     */
    @GetMapping
    public ResponseEntity<List<ResourceResponse>> getResources(@PathVariable String projectId) {
        List<ResourceResponse> resources = resourceService.getResourcesByProjectId(projectId).stream()
                .map(ResourceResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(resources);
    }

    /**
     * Get a specific resource by slug.
     * GET /_mockend/v1/projects/{projectId}/resources/{slug}
     */
    @GetMapping("/{slug}")
    public ResponseEntity<ResourceResponse> getResource(
            @PathVariable String projectId,
            @PathVariable String slug) {
        return resourceService.getResourceBySlug(projectId, slug)
                .map(ResourceResponse::from)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
