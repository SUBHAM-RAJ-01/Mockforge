package com.mockforge.inspector.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Metadata stored in request_logs.summary_json.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RequestLogSummary {

    private String query;
    private Map<String, String> headers = new LinkedHashMap<>();
    private String requestBody;
    private String scenario;
    private String responsePreview;
}
