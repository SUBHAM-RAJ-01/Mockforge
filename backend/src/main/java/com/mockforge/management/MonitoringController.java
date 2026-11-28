package com.mockforge.management;

import com.mockforge.project.domain.ProjectStatus;
import com.mockforge.project.repository.ProjectRepository;
import com.mockforge.resource.repository.ResourceRepository;
import com.mockforge.runtime.SnapshotRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Monitoring endpoint that exposes JVM, project, and resource statistics.
 * GET /_mockforge/v1/monitor/stats
 */
@RestController
@RequestMapping("/_mockforge/v1/monitor")
@RequiredArgsConstructor
public class MonitoringController {

    private final ProjectRepository projectRepository;
    private final ResourceRepository resourceRepository;
    private final SnapshotRegistry snapshotRegistry;
    private final JdbcTemplate jdbcTemplate;

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        Runtime rt = Runtime.getRuntime();
        long heapUsed = rt.totalMemory() - rt.freeMemory();
        long heapMax  = rt.maxMemory();

        long uptimeMs = ManagementFactory.getRuntimeMXBean().getUptime();

        long totalProjects   = projectRepository.count();
        long runningProjects = projectRepository.findAll().stream()
                .filter(p -> p.getStatus() == ProjectStatus.RUNNING)
                .count();
        long totalResources  = resourceRepository.count();

        // Count records stored across all SQLite tables
        long totalRecords = 0;
        try {
            Long r = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM mock_records", Long.class);
            if (r != null) totalRecords = r;
        } catch (Exception ignored) {
            // table may not exist yet
        }

        int activeSnapshots = snapshotRegistry.getSnapshotCount();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("heapUsedBytes",    heapUsed);
        body.put("heapMaxBytes",     heapMax);
        body.put("heapUsedMb",       Math.round(heapUsed / 1024.0 / 1024.0));
        body.put("heapMaxMb",        Math.round(heapMax  / 1024.0 / 1024.0));
        body.put("heapPercent",      Math.round((double) heapUsed / heapMax * 100));
        body.put("uptimeMs",         uptimeMs);
        body.put("totalProjects",    totalProjects);
        body.put("runningProjects",  runningProjects);
        body.put("totalResources",   totalResources);
        body.put("totalRecords",     totalRecords);
        body.put("activeSnapshots",  activeSnapshots);
        body.put("javaVersion",      System.getProperty("java.version"));
        body.put("availableProcessors", rt.availableProcessors());

        return ResponseEntity.ok(body);
    }
}
