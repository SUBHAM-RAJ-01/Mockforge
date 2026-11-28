package com.mockforge.runtime.model;

import com.mockforge.project.domain.StorageMode;
import com.mockforge.relationship.domain.RelationType;
import lombok.Data;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable snapshot of a project's runtime configuration.
 * This is the compiled form used by the dynamic routing engine.
 */
@Data
public class RuntimeSnapshot {

    private final String projectId;
    private final String projectName;
    private final String basePath;
    private final StorageMode storageMode;
    private final Long configVersion;
    private final List<ResourceRuntime> resources;
    private final Map<String, ResourceRuntime> resourcesBySlug;
    private final List<RelationshipRuntime> relationships;
    private final List<CustomEndpointRuntime> customEndpoints;
    private final Map<String, ScenarioRuntime> scenarios;
    private volatile String activeScenarioName;
    private final boolean authEnabled;
    private final String authToken;

    public RuntimeSnapshot(
            String projectId,
            String projectName,
            String basePath,
            StorageMode storageMode,
            Long configVersion,
            List<ResourceRuntime> resources,
            Map<String, ResourceRuntime> resourcesBySlug) {
        this(projectId, projectName, basePath, storageMode, configVersion, resources, resourcesBySlug,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(), null, false, null);
    }

    public RuntimeSnapshot(
            String projectId,
            String projectName,
            String basePath,
            StorageMode storageMode,
            Long configVersion,
            List<ResourceRuntime> resources,
            Map<String, ResourceRuntime> resourcesBySlug,
            List<RelationshipRuntime> relationships) {
        this(projectId, projectName, basePath, storageMode, configVersion, resources, resourcesBySlug,
                relationships, Collections.emptyList(), Collections.emptyMap(), null, false, null);
    }

    public RuntimeSnapshot(
            String projectId,
            String projectName,
            String basePath,
            StorageMode storageMode,
            Long configVersion,
            List<ResourceRuntime> resources,
            Map<String, ResourceRuntime> resourcesBySlug,
            List<RelationshipRuntime> relationships,
            List<CustomEndpointRuntime> customEndpoints) {
        this(projectId, projectName, basePath, storageMode, configVersion, resources, resourcesBySlug,
                relationships, customEndpoints, Collections.emptyMap(), null, false, null);
    }

    public RuntimeSnapshot(
            String projectId,
            String projectName,
            String basePath,
            StorageMode storageMode,
            Long configVersion,
            List<ResourceRuntime> resources,
            Map<String, ResourceRuntime> resourcesBySlug,
            List<RelationshipRuntime> relationships,
            List<CustomEndpointRuntime> customEndpoints,
            Map<String, ScenarioRuntime> scenarios,
            String activeScenarioName) {
        this(projectId, projectName, basePath, storageMode, configVersion, resources, resourcesBySlug,
                relationships, customEndpoints, scenarios, activeScenarioName, false, null);
    }

    public RuntimeSnapshot(
            String projectId,
            String projectName,
            String basePath,
            StorageMode storageMode,
            Long configVersion,
            List<ResourceRuntime> resources,
            Map<String, ResourceRuntime> resourcesBySlug,
            List<RelationshipRuntime> relationships,
            List<CustomEndpointRuntime> customEndpoints,
            Map<String, ScenarioRuntime> scenarios,
            String activeScenarioName,
            boolean authEnabled,
            String authToken) {
        this.projectId = projectId;
        this.projectName = projectName;
        this.basePath = basePath;
        this.storageMode = storageMode;
        this.configVersion = configVersion;
        this.resources = resources;
        this.resourcesBySlug = resourcesBySlug;
        this.relationships = relationships != null ? relationships : Collections.emptyList();
        this.customEndpoints = customEndpoints != null ? customEndpoints : Collections.emptyList();
        this.scenarios = scenarios != null ? scenarios : Collections.emptyMap();
        this.activeScenarioName = activeScenarioName;
        this.authEnabled = authEnabled;
        this.authToken = authToken;
    }

    /**
     * Match an enabled custom endpoint by HTTP method and relative path (after basePath).
     * Exact matches are preferred over parameterized ({param}) matches.
     */
    public Optional<CustomEndpointMatch> matchCustomEndpoint(String method, String relativePath) {
        if (customEndpoints == null || customEndpoints.isEmpty()) {
            return Optional.empty();
        }
        String normRel = (relativePath == null || relativePath.isEmpty()) ? "/" : relativePath;
        if (!normRel.startsWith("/")) {
            normRel = "/" + normRel;
        }
        String[] reqSegments = normRel.equals("/") ? new String[0] : normRel.substring(1).split("/");

        CustomEndpointMatch bestParamMatch = null;
        for (CustomEndpointRuntime ep : customEndpoints) {
            if (!ep.isEnabled() || !ep.getMethod().equalsIgnoreCase(method)) {
                continue;
            }
            if (ep.getPath().equals(normRel)) {
                return Optional.of(new CustomEndpointMatch(ep, Collections.emptyMap()));
            }
            if (bestParamMatch == null) {
                String epPath = ep.getPath();
                String[] epSegments = epPath.equals("/") ? new String[0] : epPath.substring(1).split("/");
                if (epSegments.length == reqSegments.length) {
                    Map<String, String> params = new LinkedHashMap<>();
                    boolean matched = true;
                    for (int i = 0; i < epSegments.length; i++) {
                        String seg = epSegments[i];
                        if (seg.startsWith("{") && seg.endsWith("}") && seg.length() > 2) {
                            params.put(seg.substring(1, seg.length() - 1), reqSegments[i]);
                        } else if (!seg.equals(reqSegments[i])) {
                            matched = false;
                            break;
                        }
                    }
                    if (matched) {
                        bestParamMatch = new CustomEndpointMatch(ep, params);
                    }
                }
            }
        }
        return Optional.ofNullable(bestParamMatch);
    }

    /**
     * Find a resource by slug.
     */
    public ResourceRuntime getResource(String slug) {
        return resourcesBySlug.get(slug);
    }

    /**
     * Check if a resource exists.
     */
    public boolean hasResource(String slug) {
        return resourcesBySlug.containsKey(slug);
    }

    /**
     * Get the full path pattern for a resource collection endpoint.
     * Example: /api/users
     */
    public String getCollectionPath(String resourceSlug) {
        return basePath + "/" + resourceSlug;
    }

    /**
     * Get the full path pattern for a resource single-item endpoint.
     * Example: /api/users/{id}
     */
    public String getSingleItemPath(String resourceSlug) {
        return basePath + "/" + resourceSlug + "/{id}";
    }

    @Data
    public static class ResourceRuntime {
        private final String id;
        private final String name;
        private final String slug;
        private final Long schemaVersion;
        private final Boolean timestamps;
        private final List<FieldRuntime> fields;
        private final Map<String, FieldRuntime> fieldsByName;

        public FieldRuntime getField(String name) {
            return fieldsByName.get(name);
        }

        public boolean hasField(String name) {
            return fieldsByName.containsKey(name);
        }
    }

    @Data
    public static class FieldRuntime {
        private final String name;
        private final String type;
        private final Boolean required;
        private final Boolean unique;
        private final Object defaultValue;
        private final Integer position;
    }

    @Data
    public static class RelationshipRuntime {
        private final String id;
        private final String sourceResourceId;
        private final String sourceResourceSlug;
        private final String targetResourceId;
        private final String targetResourceSlug;
        private final RelationType relationType;
        private final String sourceField;
        private final String targetField;
    }

    @Data
    public static class CustomEndpointRuntime {
        private final String id;
        private final String method;
        private final String path;
        private final int statusCode;
        private final Map<String, String> headers;
        private final String responseBody;
        private final int delayMs;
        private final boolean enabled;
    }

    public record CustomEndpointMatch(CustomEndpointRuntime endpoint, Map<String, String> pathParams) {}

    @Data
    public static class ScenarioRuntime {
        private final String id;
        private final String name;
        private final boolean isDefault;
        private final List<SimulationRuleRuntime> rules;
    }

    @Data
    public static class SimulationRuleRuntime {
        private final String id;
        private final int priority;
        private final String method;
        private final String pathPattern;
        private final int delayMs;
        private final int jitterMs;
        private final double failureRate;
        private final int failureStatus;
        private final String failureBody;
        private final boolean emptyCollection;
        private final int rateLimitPerMinute;
        private final Long seed;
        private final boolean enabled;
    }
}
