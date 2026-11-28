package com.mockforge.inspector.dto;

import com.mockforge.inspector.domain.RequestLog;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
public class RequestLogResponse {

    private String id;
    private String projectId;
    private String requestId;
    private String method;
    private String path;
    private int status;
    private long durationMs;
    private String query;
    private Map<String, String> headers;
    private String requestBody;
    private String scenario;
    private String responsePreview;
    private LocalDateTime createdAt;

    public static RequestLogResponse from(RequestLog log, RequestLogSummary summary) {
        return RequestLogResponse.builder()
                .id(log.getId())
                .projectId(log.getProjectId())
                .requestId(log.getRequestId())
                .method(log.getMethod())
                .path(log.getPath())
                .status(log.getStatus())
                .durationMs(log.getDurationMs())
                .query(summary.getQuery())
                .headers(summary.getHeaders())
                .requestBody(summary.getRequestBody())
                .scenario(summary.getScenario())
                .responsePreview(summary.getResponsePreview())
                .createdAt(log.getCreatedAt())
                .build();
    }
}
