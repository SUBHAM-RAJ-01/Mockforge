package com.mockforge.runtime.compiler;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mockforge.endpoint.domain.CustomEndpoint;
import com.mockforge.endpoint.dto.EndpointConfig;
import com.mockforge.project.domain.Project;
import com.mockforge.relationship.domain.Relationship;
import com.mockforge.resource.domain.Resource;
import com.mockforge.resource.domain.ResourceField;
import com.mockforge.runtime.model.RuntimeSnapshot;
import com.mockforge.simulation.domain.Scenario;
import com.mockforge.simulation.domain.SimulationRule;
import com.mockforge.simulation.dto.SimulationRuleConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Compiles a project and its resources into an executable RuntimeSnapshot.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SnapshotCompiler {

    private final ObjectMapper objectMapper;

    /**
     * Compile a project and its resources into a runtime snapshot.
     */
    public RuntimeSnapshot compile(Project project, List<Resource> resources) {
        return compile(project, resources, Collections.emptyList());
    }

    /**
     * Compile a project, its resources, and relationships into a runtime snapshot.
     */
    public RuntimeSnapshot compile(Project project, List<Resource> resources, List<Relationship> relationships) {
        return compile(project, resources, relationships, Collections.emptyList());
    }

    /**
     * Compile a project, its resources, relationships, and custom endpoints into a runtime snapshot.
     */
    public RuntimeSnapshot compile(
            Project project,
            List<Resource> resources,
            List<Relationship> relationships,
            List<CustomEndpoint> customEndpoints) {
        return compile(project, resources, relationships, customEndpoints, Collections.emptyList(), Collections.emptyMap());
    }

    /**
     * Compile a project with resources, relationships, custom endpoints, and simulation scenarios.
     */
    public RuntimeSnapshot compile(
            Project project,
            List<Resource> resources,
            List<Relationship> relationships,
            List<CustomEndpoint> customEndpoints,
            List<Scenario> scenarios,
            Map<String, List<SimulationRule>> rulesByScenarioId) {
        log.info("Compiling snapshot for project: id={}, resources={}, relationships={}, endpoints={}, scenarios={}",
                project.getId(), resources.size(), relationships.size(), customEndpoints.size(), scenarios.size());

        List<RuntimeSnapshot.ResourceRuntime> runtimeResources = resources.stream()
                .map(this::compileResource)
                .collect(Collectors.toList());

        Map<String, RuntimeSnapshot.ResourceRuntime> resourcesBySlug = new HashMap<>();
        Map<String, RuntimeSnapshot.ResourceRuntime> resourcesById = new HashMap<>();
        for (RuntimeSnapshot.ResourceRuntime res : runtimeResources) {
            resourcesBySlug.put(res.getSlug(), res);
            resourcesById.put(res.getId(), res);
        }

        List<RuntimeSnapshot.RelationshipRuntime> runtimeRelationships = relationships.stream()
                .map(rel -> compileRelationship(rel, resourcesById))
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());

        List<RuntimeSnapshot.CustomEndpointRuntime> runtimeEndpoints = customEndpoints.stream()
                .filter(ep -> Boolean.TRUE.equals(ep.getEnabled()))
                .map(this::compileEndpoint)
                .collect(Collectors.toList());

        Map<String, RuntimeSnapshot.ScenarioRuntime> runtimeScenarios = new HashMap<>();
        String activeScenarioName = null;
        for (Scenario sc : scenarios) {
            List<SimulationRule> scRules = rulesByScenarioId.getOrDefault(sc.getId(), Collections.emptyList());
            List<RuntimeSnapshot.SimulationRuleRuntime> compiledRules = scRules.stream()
                    .map(this::compileSimulationRule)
                    .collect(Collectors.toList());
            boolean isDefault = Boolean.TRUE.equals(sc.getIsDefault());
            if (isDefault) {
                activeScenarioName = sc.getName();
            }
            runtimeScenarios.put(sc.getName(), new RuntimeSnapshot.ScenarioRuntime(
                    sc.getId(), sc.getName(), isDefault, compiledRules));
        }

        RuntimeSnapshot snapshot = new RuntimeSnapshot(
                project.getId(),
                project.getName(),
                project.getBasePath(),
                project.getStorageMode(),
                project.getConfigVersion(),
                runtimeResources,
                resourcesBySlug,
                runtimeRelationships,
                runtimeEndpoints,
                runtimeScenarios,
                activeScenarioName,
                Boolean.TRUE.equals(project.getAuthEnabled()),
                project.getAuthToken()
        );

        log.info("Compiled snapshot: version={}, resources={}, relationships={}, endpoints={}, scenarios={}, basePath={}",
                snapshot.getConfigVersion(), snapshot.getResources().size(),
                snapshot.getRelationships().size(), snapshot.getCustomEndpoints().size(),
                snapshot.getScenarios().size(), snapshot.getBasePath());

        return snapshot;
    }

    private RuntimeSnapshot.SimulationRuleRuntime compileSimulationRule(SimulationRule rule) {
        SimulationRuleConfig cfg = new SimulationRuleConfig();
        if (rule.getRuleJson() != null && !rule.getRuleJson().isBlank()) {
            try {
                cfg = objectMapper.readValue(rule.getRuleJson(), SimulationRuleConfig.class);
            } catch (JsonProcessingException e) {
                log.warn("Failed to parse simulation rule {}: {}", rule.getId(), e.getMessage());
            }
        }
        return new RuntimeSnapshot.SimulationRuleRuntime(
                rule.getId(),
                rule.getPriority() != null ? rule.getPriority() : 0,
                cfg.getMethod(),
                cfg.getPathPattern(),
                cfg.getDelayMs(),
                cfg.getJitterMs(),
                cfg.getFailureRate(),
                cfg.getFailureStatus(),
                cfg.getFailureBody(),
                cfg.isEmptyCollection(),
                cfg.getRateLimitPerMinute(),
                cfg.getSeed(),
                Boolean.TRUE.equals(rule.getEnabled())
        );
    }

    private RuntimeSnapshot.CustomEndpointRuntime compileEndpoint(CustomEndpoint ep) {
        EndpointConfig config = new EndpointConfig();
        if (ep.getConfigJson() != null && !ep.getConfigJson().isBlank()) {
            try {
                config = objectMapper.readValue(ep.getConfigJson(), EndpointConfig.class);
            } catch (JsonProcessingException e) {
                log.warn("Failed to parse endpoint config for {}: {}", ep.getId(), e.getMessage());
            }
        }
        return new RuntimeSnapshot.CustomEndpointRuntime(
                ep.getId(),
                ep.getMethod(),
                ep.getPath(),
                config.getStatusCode(),
                config.getHeaders(),
                config.getResponseBody(),
                config.getDelayMs(),
                Boolean.TRUE.equals(ep.getEnabled())
        );
    }

    private RuntimeSnapshot.RelationshipRuntime compileRelationship(
            Relationship rel,
            Map<String, RuntimeSnapshot.ResourceRuntime> resourcesById) {
        RuntimeSnapshot.ResourceRuntime source = resourcesById.get(rel.getSourceResourceId());
        RuntimeSnapshot.ResourceRuntime target = resourcesById.get(rel.getTargetResourceId());
        if (source == null || target == null) {
            log.warn("Skipping relationship {} with missing resource(s)", rel.getId());
            return null;
        }
        return new RuntimeSnapshot.RelationshipRuntime(
                rel.getId(),
                source.getId(),
                source.getSlug(),
                target.getId(),
                target.getSlug(),
                rel.getRelationType(),
                rel.getSourceField(),
                rel.getTargetField()
        );
    }

    /**
     * Compile a resource into runtime form.
     */
    private RuntimeSnapshot.ResourceRuntime compileResource(Resource resource) {
        List<RuntimeSnapshot.FieldRuntime> fields = resource.getFields().stream()
                .map(this::compileField)
                .collect(Collectors.toList());

        Map<String, RuntimeSnapshot.FieldRuntime> fieldsByName = new HashMap<>();
        for (RuntimeSnapshot.FieldRuntime field : fields) {
            fieldsByName.put(field.getName(), field);
        }

        return new RuntimeSnapshot.ResourceRuntime(
                resource.getId(),
                resource.getName(),
                resource.getSlug(),
                resource.getSchemaVersion(),
                resource.getTimestamps(),
                fields,
                fieldsByName
        );
    }

    /**
     * Compile a field into runtime form.
     */
    private RuntimeSnapshot.FieldRuntime compileField(ResourceField field) {
        Object defaultValue = null;
        if (field.getDefaultJson() != null) {
            try {
                defaultValue = objectMapper.readValue(field.getDefaultJson(), Object.class);
            } catch (JsonProcessingException e) {
                log.warn("Failed to parse default value for field {}: {}", 
                        field.getName(), e.getMessage());
            }
        }

        return new RuntimeSnapshot.FieldRuntime(
                field.getName(),
                field.getFieldType().name(),
                field.getRequired(),
                field.getUniqueFlag(),
                defaultValue,
                field.getPosition()
        );
    }
}
