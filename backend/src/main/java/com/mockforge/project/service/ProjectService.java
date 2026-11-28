package com.mockforge.project.service;

import com.mockforge.common.IdGenerator;
import com.mockforge.endpoint.domain.CustomEndpoint;
import com.mockforge.endpoint.repository.CustomEndpointRepository;
import com.mockforge.project.domain.Project;
import com.mockforge.project.domain.ProjectStatus;
import com.mockforge.project.dto.CreateProjectRequest;
import com.mockforge.project.dto.UpdateProjectRequest;
import com.mockforge.project.repository.ProjectRepository;
import com.mockforge.relationship.domain.Relationship;
import com.mockforge.relationship.repository.RelationshipRepository;
import com.mockforge.resource.domain.Resource;
import com.mockforge.resource.repository.ResourceRepository;
import com.mockforge.runtime.SnapshotRegistry;
import com.mockforge.runtime.compiler.SnapshotCompiler;
import com.mockforge.runtime.model.RuntimeSnapshot;
import com.mockforge.simulation.domain.Scenario;
import com.mockforge.simulation.domain.SimulationRule;
import com.mockforge.simulation.repository.ScenarioRepository;
import com.mockforge.simulation.repository.SimulationRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Service for managing projects.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ResourceRepository resourceRepository;
    private final RelationshipRepository relationshipRepository;
    private final CustomEndpointRepository customEndpointRepository;
    private final ScenarioRepository scenarioRepository;
    private final SimulationRuleRepository simulationRuleRepository;
    private final SnapshotCompiler snapshotCompiler;
    private final SnapshotRegistry snapshotRegistry;

    /**
     * Create a new project.
     */
    @Transactional
    public Project createProject(CreateProjectRequest request) {
        String slug = generateSlug(request.getName());
        
        // Check if slug already exists
        if (projectRepository.existsBySlug(slug)) {
            throw new IllegalArgumentException("Project with similar name already exists: " + slug);
        }

        Project project = new Project();
        project.setId(IdGenerator.generateProjectId());
        project.setName(request.getName());
        project.setSlug(slug);
        project.setBasePath(request.getBasePath() != null ? request.getBasePath() : "/api");
        project.setStorageMode(request.getStorageMode());
        project.setStatus(ProjectStatus.STOPPED);
        project.setDescription(request.getDescription());

        Project saved = projectRepository.save(project);
        log.info("Created project: id={}, slug={}", saved.getId(), saved.getSlug());
        return saved;
    }

    /**
     * Get all projects.
     */
    @Transactional(readOnly = true)
    public List<Project> getAllProjects() {
        return projectRepository.findAll();
    }

    /**
     * Get project by ID.
     */
    @Transactional(readOnly = true)
    public Optional<Project> getProjectById(String id) {
        return projectRepository.findById(id);
    }

    /**
     * Get project by slug.
     */
    @Transactional(readOnly = true)
    public Optional<Project> getProjectBySlug(String slug) {
        return projectRepository.findBySlug(slug);
    }

    /**
     * Update an existing project.
     */
    @Transactional
    public Project updateProject(String id, UpdateProjectRequest request) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + id));

        boolean changed = false;

        if (request.getName() != null && !request.getName().equals(project.getName())) {
            String newSlug = generateSlug(request.getName());
            if (!newSlug.equals(project.getSlug()) && projectRepository.existsBySlug(newSlug)) {
                throw new IllegalArgumentException("Project with similar name already exists: " + newSlug);
            }
            project.setName(request.getName());
            project.setSlug(newSlug);
            changed = true;
        }

        if (request.getBasePath() != null && !request.getBasePath().equals(project.getBasePath())) {
            project.setBasePath(request.getBasePath());
            changed = true;
        }

        if (request.getStorageMode() != null && !request.getStorageMode().equals(project.getStorageMode())) {
            project.setStorageMode(request.getStorageMode());
            changed = true;
        }

        if (request.getDescription() != null && !request.getDescription().equals(project.getDescription())) {
            project.setDescription(request.getDescription());
            changed = true;
        }

        if (request.getAuthEnabled() != null && !request.getAuthEnabled().equals(project.getAuthEnabled())) {
            project.setAuthEnabled(request.getAuthEnabled());
            changed = true;
        }

        if (request.getAuthToken() != null && !request.getAuthToken().equals(project.getAuthToken())) {
            project.setAuthToken(request.getAuthToken().isBlank() ? null : request.getAuthToken().trim());
            changed = true;
        }

        if (changed) {
            project.incrementConfigVersion();
            Project updated = projectRepository.save(project);
            log.info("Updated project: id={}, version={}", updated.getId(), updated.getConfigVersion());
            return updated;
        }

        return project;
    }

    /**
     * Delete a project.
     */
    @Transactional
    public void deleteProject(String id) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + id));

        // Remove snapshot from registry
        snapshotRegistry.removeSnapshot(id);

        projectRepository.delete(project);
        log.info("Deleted project: id={}, slug={}", id, project.getSlug());
    }

    /**
     * Stop a running project - remove snapshot and set status to STOPPED.
     */
    @Transactional
    public void stopProject(String id) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + id));

        if (project.getStatus() != ProjectStatus.RUNNING) {
            throw new IllegalArgumentException("Project is not running: " + id);
        }

        snapshotRegistry.removeSnapshot(id);
        project.setStatus(ProjectStatus.STOPPED);
        projectRepository.save(project);

        log.info("Stopped project: id={}", id);
    }

    /**
     * Publish a project - compile resources into runtime snapshot and activate it.
     */
    @Transactional
    public void publishProject(String id) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + id));

        // Load all resources, relationships, and custom endpoints for this project
        List<Resource> resources = resourceRepository.findByProjectId(id);
        List<CustomEndpoint> customEndpoints = customEndpointRepository.findByProjectId(id);

        if (resources.isEmpty() && customEndpoints.isEmpty()) {
            throw new IllegalArgumentException("Cannot publish project without resources or custom endpoints");
        }

        List<Relationship> relationships = relationshipRepository.findByProjectId(id);
        List<Scenario> scenarios = scenarioRepository.findByProjectId(id);
        Map<String, List<SimulationRule>> rulesByScenario = scenarios.isEmpty()
                ? Collections.emptyMap()
                : simulationRuleRepository.findByScenarioIdInOrderByPriorityDesc(
                        scenarios.stream().map(Scenario::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(SimulationRule::getScenarioId));

        // Compile snapshot
        RuntimeSnapshot snapshot = snapshotCompiler.compile(
                project, resources, relationships, customEndpoints, scenarios, rulesByScenario);

        // Register snapshot (atomic replacement)
        snapshotRegistry.registerSnapshot(snapshot);

        // Update project status
        project.setStatus(ProjectStatus.RUNNING);
        projectRepository.save(project);

        log.info("Published project: id={}, version={}, resources={}", 
                id, snapshot.getConfigVersion(), resources.size());
    }

    /**
     * Generate a URL-safe slug from a project name.
     */
    private String generateSlug(String name) {
        return name.toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }
}
