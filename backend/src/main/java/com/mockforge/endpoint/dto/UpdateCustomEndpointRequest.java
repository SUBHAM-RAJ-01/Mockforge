package com.mockforge.endpoint.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.Map;

/**
 * Request DTO for updating a custom endpoint.
 */
@Data
public class UpdateCustomEndpointRequest {

    @Pattern(regexp = "^(GET|POST|PUT|PATCH|DELETE)$", message = "Method must be GET, POST, PUT, PATCH, or DELETE")
    private String method;

    private String path;

    @Min(value = 100, message = "Status code must be >= 100")
    @Max(value = 599, message = "Status code must be <= 599")
    private Integer statusCode;

    private Map<String, String> headers;

    private String responseBody;

    @Min(value = 0, message = "Delay cannot be negative")
    @Max(value = 10000, message = "Delay cannot exceed 10000ms")
    private Integer delayMs;

    private Boolean enabled;

    private String description;
}
