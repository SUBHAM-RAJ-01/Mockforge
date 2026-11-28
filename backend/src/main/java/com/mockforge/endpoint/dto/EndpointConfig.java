package com.mockforge.endpoint.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuration payload stored in endpoints.config_json.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EndpointConfig {

    private int statusCode = 200;
    private Map<String, String> headers = new LinkedHashMap<>();
    private String responseBody = "{}";
    private int delayMs = 0;
    private String description;
}
