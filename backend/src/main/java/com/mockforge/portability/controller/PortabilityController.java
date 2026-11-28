package com.mockforge.portability.controller;

import com.mockforge.portability.dto.ProjectBundle;
import com.mockforge.portability.service.PortabilityService;
import com.mockforge.project.domain.Project;
import com.mockforge.project.dto.ProjectResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST controller for project export/import (.mockforge.json) and OpenAPI 3.0 export.
 */
@RestController
@RequestMapping("/_mockforge/v1")
@RequiredArgsConstructor
public class PortabilityController {

    private final PortabilityService portabilityService;

    @GetMapping("/projects/{id}/export")
    public ResponseEntity<ProjectBundle> exportProject(@PathVariable String id) {
        return ResponseEntity.ok(portabilityService.exportBundle(id));
    }

    @PostMapping("/projects/import")
    public ResponseEntity<ProjectResponse> importProject(
            @RequestBody ProjectBundle bundle,
            @RequestParam(required = false) String name) {
        Project imported = portabilityService.importBundle(bundle, name);
        return ResponseEntity.status(HttpStatus.CREATED).body(ProjectResponse.from(imported));
    }

    @GetMapping("/projects/{id}/openapi.json")
    public ResponseEntity<Map<String, Object>> exportOpenApi(@PathVariable String id) {
        return ResponseEntity.ok(portabilityService.generateOpenApiSpec(id));
    }
}
