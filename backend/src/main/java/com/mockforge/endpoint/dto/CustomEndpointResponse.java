package com.mockforge.endpoint.dto;

import com.mockforge.endpoint.domain.CustomEndpoint;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Response DTO for CustomEndpoint.
 */
@Data
@Builder
public class CustomEndpointResponse {

    private String id;
    private String projectId;
    private String method;
    private String path;
    private String handlerType;
    private int statusCode;
    private Map<String, String> headers;
    private String responseBody;
    private int delayMs;
    private boolean enabled;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static CustomEndpointResponse from(CustomEndpoint ep, EndpointConfig config) {
        return CustomEndpointResponse.builder()
                .id(ep.getId())
                .projectId(ep.getProjectId())
                .method(ep.getMethod())
                .path(ep.getPath())
                .handlerType(ep.getHandlerType())
                .statusCode(config.getStatusCode())
                .headers(config.getHeaders())
                .responseBody(config.getResponseBody())
                .delayMs(config.getDelayMs())
                .enabled(Boolean.TRUE.equals(ep.getEnabled()))
                .description(config.getDescription())
                .createdAt(ep.getCreatedAt())
                .updatedAt(ep.getUpdatedAt())
                .build();
    }
}
