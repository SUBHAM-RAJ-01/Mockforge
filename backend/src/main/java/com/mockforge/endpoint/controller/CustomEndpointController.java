package com.mockforge.endpoint.controller;

import com.mockforge.endpoint.dto.CreateCustomEndpointRequest;
import com.mockforge.endpoint.dto.CustomEndpointResponse;
import com.mockforge.endpoint.dto.UpdateCustomEndpointRequest;
import com.mockforge.endpoint.service.CustomEndpointService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for managing custom endpoints within a project.
 */
@RestController
@RequestMapping("/_mockforge/v1")
@RequiredArgsConstructor
public class CustomEndpointController {

    private final CustomEndpointService endpointService;

    @GetMapping("/projects/{projectId}/endpoints")
    public ResponseEntity<List<CustomEndpointResponse>> list(@PathVariable String projectId) {
        return ResponseEntity.ok(endpointService.getByProjectId(projectId));
    }

    @PostMapping("/projects/{projectId}/endpoints")
    public ResponseEntity<CustomEndpointResponse> create(
            @PathVariable String projectId,
            @Valid @RequestBody CreateCustomEndpointRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(endpointService.create(projectId, request));
    }

    @PutMapping("/endpoints/{id}")
    public ResponseEntity<CustomEndpointResponse> update(
            @PathVariable String id,
            @Valid @RequestBody UpdateCustomEndpointRequest request) {
        return ResponseEntity.ok(endpointService.update(id, request));
    }

    @DeleteMapping("/endpoints/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        endpointService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
