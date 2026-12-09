package com.mockend.runtime;

import com.mockend.endpoint.domain.CustomEndpoint;
import com.mockend.endpoint.repository.CustomEndpointRepository;
import com.mockend.project.domain.Project;
import com.mockend.project.domain.ProjectStatus;
import com.mockend.project.repository.ProjectRepository;
import com.mockend.relationship.domain.Relationship;
import com.mockend.relationship.repository.RelationshipRepository;
import com.mockend.resource.domain.Resource;
import com.mockend.resource.repository.ResourceRepository;
import com.mockend.runtime.compiler.SnapshotCompiler;
import com.mockend.runtime.model.RuntimeSnapshot;
import com.mockend.simulation.domain.Scenario;
import com.mockend.simulation.domain.SimulationRule;
import com.mockend.simulation.repository.ScenarioRepository;
import com.mockend.simulation.repository.SimulationRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Rehydrates active runtime snapshots for RUNNING projects on application startup.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SnapshotStartupLoader {

    private final ProjectRepository projectRepository;
    private final ResourceRepository resourceRepository;
    private final RelationshipRepository relationshipRepository;
    private final CustomEndpointRepository customEndpointRepository;
    private final ScenarioRepository scenarioRepository;
    private final SimulationRuleRepository simulationRuleRepository;
    private final SnapshotCompiler snapshotCompiler;
    private final SnapshotRegistry snapshotRegistry;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional(readOnly = true)
    public void loadActiveSnapshots() {
        List<Project> runningProjects = projectRepository.findAll().stream()
                .filter(p -> p.getStatus() == ProjectStatus.RUNNING)
                .toList();

        if (runningProjects.isEmpty()) {
            return;
        }

        int loaded = 0;
        for (Project project : runningProjects) {
            List<Resource> resources = resourceRepository.findByProjectId(project.getId());
            List<CustomEndpoint> customEndpoints = customEndpointRepository.findByProjectId(project.getId());
            if (resources.isEmpty() && customEndpoints.isEmpty()) {
                continue;
            }
            List<Relationship> relationships = relationshipRepository.findByProjectId(project.getId());
            List<Scenario> scenarios = scenarioRepository.findByProjectId(project.getId());
            Map<String, List<SimulationRule>> rulesByScenario = scenarios.isEmpty()
                    ? Collections.emptyMap()
                    : simulationRuleRepository.findByScenarioIdInOrderByPriorityDesc(
                            scenarios.stream().map(Scenario::getId).toList())
                    .stream()
                    .collect(Collectors.groupingBy(SimulationRule::getScenarioId));
            RuntimeSnapshot snapshot = snapshotCompiler.compile(
                    project, resources, relationships, customEndpoints, scenarios, rulesByScenario);
            snapshotRegistry.registerSnapshot(snapshot);
            loaded++;
        }

        log.info("Rehydrated {} active runtime snapshot(s) on startup", loaded);
    }
}
