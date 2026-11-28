package com.mockforge.portability.service;

import com.mockforge.endpoint.domain.CustomEndpoint;
import com.mockforge.endpoint.dto.CreateCustomEndpointRequest;
import com.mockforge.endpoint.dto.EndpointConfig;
import com.mockforge.endpoint.repository.CustomEndpointRepository;
import com.mockforge.endpoint.service.CustomEndpointService;
import com.mockforge.portability.dto.ProjectBundle;
import com.mockforge.project.domain.Project;
import com.mockforge.project.domain.StorageMode;
import com.mockforge.project.dto.CreateProjectRequest;
import com.mockforge.project.repository.ProjectRepository;
import com.mockforge.project.service.ProjectService;
import com.mockforge.relationship.domain.Relationship;
import com.mockforge.relationship.dto.CreateRelationshipRequest;
import com.mockforge.relationship.repository.RelationshipRepository;
import com.mockforge.relationship.service.RelationshipService;
import com.mockforge.resource.domain.FieldType;
import com.mockforge.resource.domain.Resource;
import com.mockforge.resource.domain.ResourceField;
import com.mockforge.resource.dto.CreateResourceRequest;
import com.mockforge.resource.dto.FieldDefinition;
import com.mockforge.resource.repository.ResourceRepository;
import com.mockforge.resource.service.ResourceService;
import com.mockforge.simulation.domain.Scenario;
import com.mockforge.simulation.domain.SimulationRule;
import com.mockforge.simulation.dto.CreateScenarioRequest;
import com.mockforge.simulation.dto.CreateSimulationRuleRequest;
import com.mockforge.simulation.dto.SimulationRuleConfig;
import com.mockforge.simulation.repository.ScenarioRepository;
import com.mockforge.simulation.repository.SimulationRuleRepository;
import com.mockforge.simulation.service.SimulationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Handles exporting/importing .mockforge.json bundles and generating OpenAPI 3.0.3 specs.
 */
@Service
@RequiredArgsConstructor
public class PortabilityService {

    private final ProjectRepository projectRepository;
    private final ProjectService projectService;
    private final ResourceRepository resourceRepository;
    private final ResourceService resourceService;
    private final RelationshipRepository relationshipRepository;
    private final RelationshipService relationshipService;
    private final CustomEndpointRepository customEndpointRepository;
    private final CustomEndpointService customEndpointService;
    private final ScenarioRepository scenarioRepository;
    private final SimulationRuleRepository simulationRuleRepository;
    private final SimulationService simulationService;

    @Transactional(readOnly = true)
    public ProjectBundle exportBundle(String projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + projectId));

        List<Resource> resources = resourceRepository.findByProjectId(projectId);
        Map<String, String> resourceIdToSlug = new HashMap<>();
        List<ProjectBundle.ResourceMeta> resourceMetas = new ArrayList<>();
        for (Resource r : resources) {
            resourceIdToSlug.put(r.getId(), r.getSlug());
            List<ProjectBundle.FieldMeta> fields = r.getFields().stream()
                    .map(f -> new ProjectBundle.FieldMeta(
                            f.getName(),
                            f.getFieldType(),
                            Boolean.TRUE.equals(f.getRequired()),
                            Boolean.TRUE.equals(f.getUniqueFlag()),
                            f.getDefaultJson()
                    ))
                    .toList();
            resourceMetas.add(new ProjectBundle.ResourceMeta(
                    r.getName(), r.getSlug(), Boolean.TRUE.equals(r.getTimestamps()), fields));
        }

        List<ProjectBundle.RelationshipMeta> relMetas = relationshipRepository.findByProjectId(projectId).stream()
                .filter(rel -> resourceIdToSlug.containsKey(rel.getSourceResourceId())
                        && resourceIdToSlug.containsKey(rel.getTargetResourceId()))
                .map(rel -> new ProjectBundle.RelationshipMeta(
                        resourceIdToSlug.get(rel.getSourceResourceId()),
                        resourceIdToSlug.get(rel.getTargetResourceId()),
                        rel.getRelationType(),
                        rel.getSourceField(),
                        rel.getTargetField()
                ))
                .toList();

        List<ProjectBundle.EndpointMeta> endpointMetas = customEndpointRepository.findByProjectId(projectId).stream()
                .map(ep -> {
                    EndpointConfig cfg = customEndpointService.parseConfig(ep);
                    return new ProjectBundle.EndpointMeta(
                            ep.getMethod(),
                            ep.getPath(),
                            cfg.getStatusCode(),
                            cfg.getHeaders(),
                            cfg.getResponseBody(),
                            cfg.getDelayMs(),
                            Boolean.TRUE.equals(ep.getEnabled()),
                            cfg.getDescription()
                    );
                })
                .toList();

        List<Scenario> scenarios = scenarioRepository.findByProjectId(projectId);
        List<ProjectBundle.ScenarioMeta> scenarioMetas = new ArrayList<>();
        for (Scenario sc : scenarios) {
            List<ProjectBundle.RuleMeta> rules = simulationRuleRepository
                    .findByScenarioIdOrderByPriorityDesc(sc.getId())
                    .stream()
                    .map(r -> {
                        SimulationRuleConfig cfg = simulationService.parseConfig(r);
                        return new ProjectBundle.RuleMeta(
                                r.getPriority() != null ? r.getPriority() : 0,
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
                                Boolean.TRUE.equals(r.getEnabled())
                        );
                    })
                    .toList();
            scenarioMetas.add(new ProjectBundle.ScenarioMeta(
                    sc.getName(), Boolean.TRUE.equals(sc.getIsDefault()), rules));
        }

        return new ProjectBundle(
                "1.0",
                LocalDateTime.now(),
                new ProjectBundle.ProjectMeta(
                        project.getName(),
                        project.getBasePath(),
                        project.getStorageMode(),
                        project.getDescription()
                ),
                resourceMetas,
                relMetas,
                endpointMetas,
                scenarioMetas
        );
    }

    @Transactional
    public Project importBundle(ProjectBundle bundle, String nameOverride) {
        if (bundle == null || bundle.getProject() == null) {
            throw new IllegalArgumentException("Invalid bundle: missing project metadata");
        }

        String desiredName = (nameOverride != null && !nameOverride.isBlank())
                ? nameOverride.trim()
                : bundle.getProject().getName();
        if (desiredName == null || desiredName.isBlank()) {
            desiredName = "Imported Project";
        }
        String finalName = desiredName;
        int suffix = 1;
        while (projectRepository.existsBySlug(finalName.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", ""))) {
            finalName = desiredName + " (" + suffix++ + ")";
        }

        CreateProjectRequest projReq = new CreateProjectRequest();
        projReq.setName(finalName);
        projReq.setBasePath(bundle.getProject().getBasePath() != null ? bundle.getProject().getBasePath() : "/api");
        projReq.setStorageMode(bundle.getProject().getStorageMode() != null
                ? bundle.getProject().getStorageMode() : StorageMode.PERSISTENT);
        projReq.setDescription(bundle.getProject().getDescription());

        Project createdProject = projectService.createProject(projReq);
        String projectId = createdProject.getId();

        Map<String, String> slugToResourceId = new HashMap<>();
        if (bundle.getResources() != null) {
            for (ProjectBundle.ResourceMeta rm : bundle.getResources()) {
                CreateResourceRequest rReq = new CreateResourceRequest();
                rReq.setName(rm.getName());
                rReq.setTimestamps(rm.isTimestamps());
                List<FieldDefinition> fDefs = rm.getFields() == null ? List.of() : rm.getFields().stream()
                        .map(fm -> {
                            FieldDefinition fd = new FieldDefinition();
                            fd.setName(fm.getName());
                            fd.setType(fm.getType());
                            fd.setRequired(fm.isRequired());
                            fd.setUnique(fm.isUnique());
                            fd.setDefaultValue(fm.getDefaultValue());
                            return fd;
                        })
                        .toList();
                rReq.setFields(fDefs);
                Resource createdRes = resourceService.createResource(projectId, rReq);
                slugToResourceId.put(createdRes.getSlug(), createdRes.getId());
                if (rm.getSlug() != null) {
                    slugToResourceId.put(rm.getSlug(), createdRes.getId());
                }
            }
        }

        if (bundle.getRelationships() != null) {
            for (ProjectBundle.RelationshipMeta relm : bundle.getRelationships()) {
                String srcId = slugToResourceId.get(relm.getSourceSlug());
                String tgtId = slugToResourceId.get(relm.getTargetSlug());
                if (srcId != null && tgtId != null) {
                    CreateRelationshipRequest relReq = new CreateRelationshipRequest();
                    relReq.setSourceResourceId(srcId);
                    relReq.setTargetResourceId(tgtId);
                    relReq.setRelationType(relm.getRelationType());
                    relReq.setSourceField(relm.getSourceField());
                    relReq.setTargetField(relm.getTargetField());
                    relationshipService.createRelationship(projectId, relReq);
                }
            }
        }

        if (bundle.getCustomEndpoints() != null) {
            for (ProjectBundle.EndpointMeta epm : bundle.getCustomEndpoints()) {
                CreateCustomEndpointRequest epReq = new CreateCustomEndpointRequest();
                epReq.setMethod(epm.getMethod());
                epReq.setPath(epm.getPath());
                epReq.setStatusCode(epm.getStatusCode());
                epReq.setHeaders(epm.getHeaders());
                epReq.setResponseBody(epm.getResponseBody());
                epReq.setDelayMs(epm.getDelayMs());
                epReq.setEnabled(epm.isEnabled());
                epReq.setDescription(epm.getDescription());
                customEndpointService.create(projectId, epReq);
            }
        }

        if (bundle.getScenarios() != null) {
            for (ProjectBundle.ScenarioMeta scm : bundle.getScenarios()) {
                CreateScenarioRequest scReq = new CreateScenarioRequest();
                scReq.setName(scm.getName());
                scReq.setIsDefault(scm.isDefault());
                var createdSc = simulationService.createScenario(projectId, scReq);
                if (scm.getRules() != null) {
                    for (ProjectBundle.RuleMeta rm : scm.getRules()) {
                        CreateSimulationRuleRequest ruleReq = new CreateSimulationRuleRequest();
                        ruleReq.setPriority(rm.getPriority());
                        ruleReq.setMethod(rm.getMethod());
                        ruleReq.setPathPattern(rm.getPathPattern());
                        ruleReq.setDelayMs(rm.getDelayMs());
                        ruleReq.setJitterMs(rm.getJitterMs());
                        ruleReq.setFailureRate(rm.getFailureRate());
                        ruleReq.setFailureStatus(rm.getFailureStatus());
                        ruleReq.setFailureBody(rm.getFailureBody());
                        ruleReq.setEmptyCollection(rm.isEmptyCollection());
                        ruleReq.setRateLimitPerMinute(rm.getRateLimitPerMinute());
                        ruleReq.setSeed(rm.getSeed());
                        ruleReq.setEnabled(rm.isEnabled());
                        simulationService.addRule(createdSc.getId(), ruleReq);
                    }
                }
            }
        }

        return createdProject;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> generateOpenApiSpec(String projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + projectId));

        List<Resource> resources = resourceRepository.findByProjectId(projectId);
        List<CustomEndpoint> endpoints = customEndpointRepository.findByProjectId(projectId);

        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("openapi", "3.0.3");
        spec.put("info", Map.of(
                "title", project.getName(),
                "version", "v" + project.getConfigVersion(),
                "description", project.getDescription() != null ? project.getDescription() : "Generated by MockForge"
        ));
        spec.put("servers", List.of(Map.of(
                "url", "http://localhost:8080" + project.getBasePath(),
                "description", "Local MockForge runtime"
        )));

        Map<String, Object> paths = new LinkedHashMap<>();
        Map<String, Object> schemas = new LinkedHashMap<>();

        for (Resource r : resources) {
            schemas.put(r.getName(), buildResourceSchema(r));

            String colPath = "/" + r.getSlug();
            Map<String, Object> colOps = new LinkedHashMap<>();
            colOps.put("get", Map.of(
                    "summary", "List " + r.getName(),
                    "tags", List.of(r.getName()),
                    "responses", Map.of("200", Map.of("description", "Paginated list of " + r.getName()))
            ));
            colOps.put("post", Map.of(
                    "summary", "Create " + r.getName(),
                    "tags", List.of(r.getName()),
                    "requestBody", Map.of(
                            "required", true,
                            "content", Map.of("application/json", Map.of(
                                    "schema", Map.of("$ref", "#/components/schemas/" + r.getName())
                            ))
                    ),
                    "responses", Map.of("201", Map.of("description", "Created " + r.getName()))
            ));
            paths.put(colPath, colOps);

            String itemPath = "/" + r.getSlug() + "/{id}";
            Map<String, Object> idParam = Map.of(
                    "name", "id", "in", "path", "required", true, "schema", Map.of("type", "string")
            );
            Map<String, Object> itemOps = new LinkedHashMap<>();
            itemOps.put("get", Map.of(
                    "summary", "Get " + r.getName() + " by ID",
                    "tags", List.of(r.getName()),
                    "parameters", List.of(idParam),
                    "responses", Map.of("200", Map.of("description", r.getName() + " record"), "404", Map.of("description", "Not found"))
            ));
            itemOps.put("put", Map.of(
                    "summary", "Replace " + r.getName(),
                    "tags", List.of(r.getName()),
                    "parameters", List.of(idParam),
                    "responses", Map.of("200", Map.of("description", "Updated " + r.getName()))
            ));
            itemOps.put("patch", Map.of(
                    "summary", "Update " + r.getName(),
                    "tags", List.of(r.getName()),
                    "parameters", List.of(idParam),
                    "responses", Map.of("200", Map.of("description", "Updated " + r.getName()))
            ));
            itemOps.put("delete", Map.of(
                    "summary", "Delete " + r.getName(),
                    "tags", List.of(r.getName()),
                    "parameters", List.of(idParam),
                    "responses", Map.of("204", Map.of("description", "Deleted"))
            ));
            paths.put(itemPath, itemOps);
        }

        for (CustomEndpoint ep : endpoints) {
            if (!Boolean.TRUE.equals(ep.getEnabled())) continue;
            EndpointConfig cfg = customEndpointService.parseConfig(ep);
            @SuppressWarnings("unchecked")
            Map<String, Object> pathOps = (Map<String, Object>) paths.computeIfAbsent(ep.getPath(), k -> new LinkedHashMap<>());
            pathOps.put(ep.getMethod().toLowerCase(Locale.ROOT), Map.of(
                    "summary", cfg.getDescription() != null ? cfg.getDescription() : "Custom " + ep.getMethod() + " " + ep.getPath(),
                    "tags", List.of("Custom Endpoints"),
                    "responses", Map.of(String.valueOf(cfg.getStatusCode()), Map.of("description", "Custom response"))
            ));
        }

        spec.put("paths", paths);
        spec.put("components", Map.of("schemas", schemas));
        return spec;
    }

    private Map<String, Object> buildResourceSchema(Resource r) {
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        properties.put("id", Map.of("type", "string", "readOnly", true));

        for (ResourceField f : r.getFields()) {
            properties.put(f.getName(), mapFieldType(f.getFieldType()));
            if (Boolean.TRUE.equals(f.getRequired())) {
                required.add(f.getName());
            }
        }
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        return schema;
    }

    private Map<String, Object> mapFieldType(FieldType type) {
        return switch (type) {
            case INTEGER -> Map.of("type", "integer");
            case NUMBER -> Map.of("type", "number");
            case BOOLEAN -> Map.of("type", "boolean");
            case ARRAY -> Map.of("type", "array", "items", Map.of("type", "object"));
            case JSON -> Map.of("type", "object");
            case EMAIL -> Map.of("type", "string", "format", "email");
            case UUID -> Map.of("type", "string", "format", "uuid");
            case DATE -> Map.of("type", "string", "format", "date");
            case DATETIME -> Map.of("type", "string", "format", "date-time");
            case URL -> Map.of("type", "string", "format", "uri");
            default -> Map.of("type", "string");
        };
    }
}
