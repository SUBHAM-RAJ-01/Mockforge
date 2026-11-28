package com.mockforge.endpoint.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mockforge.common.IdGenerator;
import com.mockforge.endpoint.domain.CustomEndpoint;
import com.mockforge.endpoint.dto.CreateCustomEndpointRequest;
import com.mockforge.endpoint.dto.CustomEndpointResponse;
import com.mockforge.endpoint.dto.EndpointConfig;
import com.mockforge.endpoint.dto.UpdateCustomEndpointRequest;
import com.mockforge.endpoint.repository.CustomEndpointRepository;
import com.mockforge.project.domain.Project;
import com.mockforge.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Service for managing custom endpoints.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomEndpointService {

    private final CustomEndpointRepository endpointRepository;
    private final ProjectRepository projectRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<CustomEndpointResponse> getByProjectId(String projectId) {
        return endpointRepository.findByProjectId(projectId).stream()
                .map(ep -> CustomEndpointResponse.from(ep, parseConfig(ep)))
                .collect(Collectors.toList());
    }

    @Transactional
    public CustomEndpointResponse create(String projectId, CreateCustomEndpointRequest request) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + projectId));

        String method = request.getMethod().toUpperCase(Locale.ROOT);
        String path = normalizePath(request.getPath());

        if (endpointRepository.existsByProjectIdAndMethodAndPath(projectId, method, path)) {
            throw new IllegalArgumentException("Custom endpoint already exists: " + method + " " + path);
        }

        EndpointConfig config = new EndpointConfig(
                request.getStatusCode() != null ? request.getStatusCode() : 200,
                request.getHeaders() != null ? new LinkedHashMap<>(request.getHeaders()) : new LinkedHashMap<>(),
                request.getResponseBody() != null ? request.getResponseBody() : "{}",
                request.getDelayMs() != null ? request.getDelayMs() : 0,
                request.getDescription()
        );

        CustomEndpoint ep = new CustomEndpoint();
        ep.setId(IdGenerator.generateEndpointId());
        ep.setProjectId(projectId);
        ep.setMethod(method);
        ep.setPath(path);
        ep.setHandlerType("STATIC_TEMPLATE");
        ep.setConfigJson(serializeConfig(config));
        ep.setEnabled(request.getEnabled() == null || request.getEnabled());

        CustomEndpoint saved = endpointRepository.save(ep);
        project.incrementConfigVersion();
        projectRepository.save(project);

        log.info("Created custom endpoint: id={}, projectId={}, {} {}", saved.getId(), projectId, method, path);
        return CustomEndpointResponse.from(saved, config);
    }

    @Transactional
    public CustomEndpointResponse update(String id, UpdateCustomEndpointRequest request) {
        CustomEndpoint ep = endpointRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Custom endpoint not found: " + id));

        Project project = projectRepository.findById(ep.getProjectId())
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + ep.getProjectId()));

        String newMethod = request.getMethod() != null ? request.getMethod().toUpperCase(Locale.ROOT) : ep.getMethod();
        String newPath = request.getPath() != null ? normalizePath(request.getPath()) : ep.getPath();

        if ((!newMethod.equals(ep.getMethod()) || !newPath.equals(ep.getPath()))
                && endpointRepository.existsByProjectIdAndMethodAndPath(ep.getProjectId(), newMethod, newPath)) {
            throw new IllegalArgumentException("Custom endpoint already exists: " + newMethod + " " + newPath);
        }

        ep.setMethod(newMethod);
        ep.setPath(newPath);
        if (request.getEnabled() != null) {
            ep.setEnabled(request.getEnabled());
        }

        EndpointConfig config = parseConfig(ep);
        if (request.getStatusCode() != null) config.setStatusCode(request.getStatusCode());
        if (request.getHeaders() != null) config.setHeaders(new LinkedHashMap<>(request.getHeaders()));
        if (request.getResponseBody() != null) config.setResponseBody(request.getResponseBody());
        if (request.getDelayMs() != null) config.setDelayMs(request.getDelayMs());
        if (request.getDescription() != null) config.setDescription(request.getDescription());

        ep.setConfigJson(serializeConfig(config));
        CustomEndpoint saved = endpointRepository.save(ep);

        project.incrementConfigVersion();
        projectRepository.save(project);

        log.info("Updated custom endpoint: id={}, {} {}", saved.getId(), saved.getMethod(), saved.getPath());
        return CustomEndpointResponse.from(saved, config);
    }

    @Transactional
    public void delete(String id) {
        CustomEndpoint ep = endpointRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Custom endpoint not found: " + id));

        Project project = projectRepository.findById(ep.getProjectId()).orElse(null);
        endpointRepository.delete(ep);

        if (project != null) {
            project.incrementConfigVersion();
            projectRepository.save(project);
        }
        log.info("Deleted custom endpoint: id={}", id);
    }

    public EndpointConfig parseConfig(CustomEndpoint ep) {
        if (ep.getConfigJson() == null || ep.getConfigJson().isBlank()) {
            return new EndpointConfig();
        }
        try {
            return objectMapper.readValue(ep.getConfigJson(), EndpointConfig.class);
        } catch (JsonProcessingException e) {
            log.warn("Failed to parse configJson for endpoint {}: {}", ep.getId(), e.getMessage());
            return new EndpointConfig();
        }
    }

    private String serializeConfig(EndpointConfig config) {
        try {
            return objectMapper.writeValueAsString(config);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize endpoint configuration", e);
        }
    }

    public static String normalizePath(String rawPath) {
        String trimmed = rawPath == null ? "/" : rawPath.trim();
        if (trimmed.isEmpty()) {
            return "/";
        }
        String withLeading = trimmed.startsWith("/") ? trimmed : "/" + trimmed;
        if (withLeading.length() > 1 && withLeading.endsWith("/")) {
            return withLeading.substring(0, withLeading.length() - 1);
        }
        return withLeading;
    }
}
