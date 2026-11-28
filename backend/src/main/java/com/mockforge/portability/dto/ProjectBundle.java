package com.mockforge.portability.dto;

import com.mockforge.project.domain.StorageMode;
import com.mockforge.relationship.domain.RelationType;
import com.mockforge.resource.domain.FieldType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Portable .mockforge.json bundle for exporting and importing full projects.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProjectBundle {

    private String formatVersion = "1.0";
    private LocalDateTime exportedAt;
    private ProjectMeta project;
    private List<ResourceMeta> resources = new ArrayList<>();
    private List<RelationshipMeta> relationships = new ArrayList<>();
    private List<EndpointMeta> customEndpoints = new ArrayList<>();
    private List<ScenarioMeta> scenarios = new ArrayList<>();

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectMeta {
        private String name;
        private String basePath;
        private StorageMode storageMode;
        private String description;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResourceMeta {
        private String name;
        private String slug;
        private boolean timestamps = true;
        private List<FieldMeta> fields = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldMeta {
        private String name;
        private FieldType type;
        private boolean required;
        private boolean unique;
        private Object defaultValue;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RelationshipMeta {
        private String sourceSlug;
        private String targetSlug;
        private RelationType relationType;
        private String sourceField;
        private String targetField;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EndpointMeta {
        private String method;
        private String path;
        private int statusCode = 200;
        private Map<String, String> headers = new LinkedHashMap<>();
        private String responseBody = "{}";
        private int delayMs = 0;
        private boolean enabled = true;
        private String description;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScenarioMeta {
        private String name;
        private boolean isDefault;
        private List<RuleMeta> rules = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RuleMeta {
        private int priority;
        private String method = "*";
        private String pathPattern = "*";
        private int delayMs;
        private int jitterMs;
        private double failureRate;
        private int failureStatus = 500;
        private String failureBody;
        private boolean emptyCollection;
        private int rateLimitPerMinute;
        private Long seed;
        private boolean enabled = true;
    }
}
