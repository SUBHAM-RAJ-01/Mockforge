package com.mockforge.inspector.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mockforge.common.IdGenerator;
import com.mockforge.inspector.domain.RequestLog;
import com.mockforge.inspector.dto.RequestLogResponse;
import com.mockforge.inspector.dto.RequestLogSummary;
import com.mockforge.inspector.repository.RequestLogRepository;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Non-blocking request logging service backed by a bounded queue.
 * Queue overflow drops logs cleanly without stalling the runtime engine.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RequestLogService {

    private static final Set<String> SENSITIVE_HEADERS = Set.of(
            "authorization", "cookie", "set-cookie", "x-api-key", "proxy-authorization"
    );

    private final RequestLogRepository repository;
    private final ObjectMapper objectMapper;

    @Value("${mockforge.runtime.request-log-queue-size:1000}")
    private int queueSize;

    private final Object writeLock = new Object();
    private BlockingQueue<RequestLog> queue;
    private ExecutorService worker;
    private volatile boolean running = true;

    @PostConstruct
    void startWorker() {
        this.queue = new ArrayBlockingQueue<>(Math.max(100, queueSize));
    }

    @PreDestroy
    void stopWorker() {
        flushPending();
    }

    /**
     * Enqueue a request log without blocking the calling HTTP thread.
     */
    public void captureAsync(
            String projectId,
            String method,
            String path,
            String query,
            Map<String, String> rawHeaders,
            String requestBody,
            int status,
            long durationMs,
            String scenario,
            String responsePreview) {

        if (queue == null || projectId == null) {
            return;
        }

        Map<String, String> redactedHeaders = new LinkedHashMap<>();
        if (rawHeaders != null) {
            rawHeaders.forEach((k, v) -> {
                if (k != null) {
                    boolean sensitive = SENSITIVE_HEADERS.contains(k.toLowerCase(Locale.ROOT));
                    redactedHeaders.put(k, sensitive ? "***REDACTED***" : v);
                }
            });
        }

        String truncatedPreview = responsePreview;
        if (truncatedPreview != null && truncatedPreview.length() > 1500) {
            truncatedPreview = truncatedPreview.substring(0, 1500) + "...";
        }

        RequestLogSummary summary = new RequestLogSummary(
                query,
                redactedHeaders,
                requestBody,
                scenario,
                truncatedPreview
        );

        RequestLog entry = new RequestLog();
        entry.setId(IdGenerator.generate("log"));
        entry.setProjectId(projectId);
        entry.setRequestId(IdGenerator.generateRequestId());
        entry.setMethod(method);
        entry.setPath(path);
        entry.setStatus(status);
        entry.setDurationMs(durationMs);
        entry.setSummaryJson(serializeSummary(summary));
        entry.setCreatedAt(LocalDateTime.now());

        if (!queue.offer(entry)) {
            log.debug("Request log queue full — dropping log for {} {}", method, path);
        }
    }

    /**
     * Flush queued logs synchronously (primarily for deterministic testing).
     */
    public void flushPending() {
        if (queue == null) return;
        synchronized (writeLock) {
            List<RequestLog> batch = new java.util.ArrayList<>();
            queue.drainTo(batch);
            if (!batch.isEmpty()) {
                repository.saveAll(batch);
            }
        }
    }

    public List<RequestLogResponse> getLogs(String projectId, int limit, String methodFilter, String search) {
        flushPending();
        int capped = Math.min(Math.max(1, limit), 200);
        return repository.findByProjectIdOrderByCreatedAtDesc(projectId, PageRequest.of(0, capped))
                .stream()
                .filter(l -> methodFilter == null || methodFilter.isBlank()
                        || l.getMethod().equalsIgnoreCase(methodFilter.trim()))
                .filter(l -> search == null || search.isBlank()
                        || l.getPath().toLowerCase(Locale.ROOT).contains(search.trim().toLowerCase(Locale.ROOT))
                        || String.valueOf(l.getStatus()).contains(search.trim()))
                .map(l -> RequestLogResponse.from(l, parseSummary(l)))
                .collect(Collectors.toList());
    }

    public Optional<RequestLogResponse> getLog(String id) {
        flushPending();
        return repository.findById(id).map(l -> RequestLogResponse.from(l, parseSummary(l)));
    }

    @Transactional
    public void clearLogs(String projectId) {
        if (queue != null) {
            queue.removeIf(item -> projectId.equals(item.getProjectId()));
        }
        synchronized (writeLock) {
            repository.deleteByProjectId(projectId);
        }
    }

    private void drainLoop() {
        while (running) {
            try {
                Thread.sleep(250);
                flushPending();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.warn("Failed to persist request log: {}", e.getMessage());
            }
        }
    }

    private RequestLogSummary parseSummary(RequestLog logEntry) {
        if (logEntry.getSummaryJson() == null || logEntry.getSummaryJson().isBlank()) {
            return new RequestLogSummary();
        }
        try {
            return objectMapper.readValue(logEntry.getSummaryJson(), RequestLogSummary.class);
        } catch (JsonProcessingException e) {
            return new RequestLogSummary();
        }
    }

    private String serializeSummary(RequestLogSummary summary) {
        try {
            return objectMapper.writeValueAsString(summary);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }
}
