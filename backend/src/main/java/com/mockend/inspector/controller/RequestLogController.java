package com.mockend.inspector.controller;

import com.mockend.inspector.dto.RequestLogResponse;
import com.mockend.inspector.service.RequestLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for the Request Inspector.
 */
@RestController
@RequestMapping("/_mockend/v1")
@RequiredArgsConstructor
public class RequestLogController {

    private final RequestLogService requestLogService;

    @GetMapping("/projects/{projectId}/logs")
    public ResponseEntity<List<RequestLogResponse>> listLogs(
            @PathVariable String projectId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) String method,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(requestLogService.getLogs(projectId, limit, method, search));
    }

    @GetMapping("/logs/{id}")
    public ResponseEntity<RequestLogResponse> getLog(@PathVariable String id) {
        return requestLogService.getLog(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/projects/{projectId}/logs")
    public ResponseEntity<Void> clearLogs(@PathVariable String projectId) {
        requestLogService.clearLogs(projectId);
        return ResponseEntity.noContent().build();
    }
}
