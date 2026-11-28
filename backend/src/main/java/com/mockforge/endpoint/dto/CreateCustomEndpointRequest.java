package com.mockforge.endpoint.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.Map;

/**
 * Request DTO for creating a custom endpoint.
 */
@Data
public class CreateCustomEndpointRequest {

    @NotBlank(message = "HTTP method is required")
    @Pattern(regexp = "^(GET|POST|PUT|PATCH|DELETE)$", message = "Method must be GET, POST, PUT, PATCH, or DELETE")
    private String method = "GET";

    @NotBlank(message = "Path is required")
    private String path;

    @Min(value = 100, message = "Status code must be >= 100")
    @Max(value = 599, message = "Status code must be <= 599")
    private Integer statusCode = 200;

    private Map<String, String> headers;

    private String responseBody = "{}";

    @Min(value = 0, message = "Delay cannot be negative")
    @Max(value = 10000, message = "Delay cannot exceed 10000ms")
    private Integer delayMs = 0;

    private Boolean enabled = true;

    private String description;
}
