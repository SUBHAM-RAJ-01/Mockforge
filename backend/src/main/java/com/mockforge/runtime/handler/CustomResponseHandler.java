package com.mockforge.runtime.handler;

import com.mockforge.runtime.model.RuntimeSnapshot;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Evaluates and builds responses for custom endpoints.
 * Supports safe template variables:
 * - {{uuid}}
 * - {{now}}
 * - {{timestamp}}
 * - {{method}}
 * - {{path}}
 * - {{params.<name>}}
 * - {{query.<name>}}
 * - {{body.<field>}}
 */
@Component
@Slf4j
public class CustomResponseHandler {

    private static final Pattern TEMPLATE_PATTERN = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.]+)\\s*}}");

    @Value("${mockforge.runtime.max-delay-ms:10000}")
    private int maxDelayMs;

    public ResponseEntity<String> handle(
            RuntimeSnapshot.CustomEndpointMatch match,
            HttpServletRequest request,
            Map<String, Object> body) {

        RuntimeSnapshot.CustomEndpointRuntime ep = match.endpoint();

        // Apply configured delay (capped at maxDelayMs)
        int delay = Math.min(Math.max(0, ep.getDelayMs()), maxDelayMs);
        if (delay > 0) {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        String renderedBody = renderTemplate(
                ep.getResponseBody() != null ? ep.getResponseBody() : "{}",
                match.pathParams(),
                request,
                body
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (ep.getHeaders() != null) {
            ep.getHeaders().forEach((k, v) -> {
                if (k != null && !k.isBlank() && v != null) {
                    headers.set(k.trim(), v);
                }
            });
        }

        return ResponseEntity
                .status(ep.getStatusCode())
                .headers(headers)
                .body(renderedBody);
    }

    private String renderTemplate(
            String template,
            Map<String, String> pathParams,
            HttpServletRequest request,
            Map<String, Object> body) {

        Matcher matcher = TEMPLATE_PATTERN.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String replacement = resolveVariable(key, pathParams, request, body);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String resolveVariable(
            String key,
            Map<String, String> pathParams,
            HttpServletRequest request,
            Map<String, Object> body) {

        if ("uuid".equals(key)) {
            return UUID.randomUUID().toString();
        }
        if ("now".equals(key)) {
            return Instant.now().toString();
        }
        if ("timestamp".equals(key)) {
            return String.valueOf(System.currentTimeMillis());
        }
        if ("method".equals(key)) {
            return request.getMethod();
        }
        if ("path".equals(key)) {
            return request.getRequestURI();
        }
        if (key.startsWith("params.") && pathParams != null) {
            String paramName = key.substring("params.".length());
            return pathParams.getOrDefault(paramName, "");
        }
        if (key.startsWith("query.")) {
            String queryName = key.substring("query.".length());
            String val = request.getParameter(queryName);
            return val != null ? val : "";
        }
        if (key.startsWith("body.") && body != null) {
            String fieldName = key.substring("body.".length());
            Object val = body.get(fieldName);
            return val != null ? String.valueOf(val) : "";
        }
        return "";
    }
}
