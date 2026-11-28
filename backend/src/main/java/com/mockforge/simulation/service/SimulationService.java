package com.mockforge.simulation.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mockforge.common.IdGenerator;
import com.mockforge.project.domain.Project;
import com.mockforge.project.repository.ProjectRepository;
import com.mockforge.runtime.SnapshotRegistry;
import com.mockforge.simulation.domain.Scenario;
import com.mockforge.simulation.domain.SimulationRule;
import com.mockforge.simulation.dto.CreateScenarioRequest;
import com.mockforge.simulation.dto.CreateSimulationRuleRequest;
import com.mockforge.simulation.dto.ScenarioResponse;
import com.mockforge.simulation.dto.SimulationRuleConfig;
import com.mockforge.simulation.dto.SimulationRuleResponse;
import com.mockforge.simulation.repository.ScenarioRepository;
import com.mockforge.simulation.repository.SimulationRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service for managing simulation scenarios and rules.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SimulationService {

    private final ScenarioRepository scenarioRepository;
    private final SimulationRuleRepository ruleRepository;
    private final ProjectRepository projectRepository;
    private final SnapshotRegistry snapshotRegistry;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<ScenarioResponse> getScenariosByProject(String projectId) {
        List<Scenario> scenarios = scenarioRepository.findByProjectId(projectId);
        if (scenarios.isEmpty()) {
            return List.of();
        }
        List<String> scenarioIds = scenarios.stream().map(Scenario::getId).toList();
        Map<String, List<SimulationRuleResponse>> rulesByScenario = ruleRepository
                .findByScenarioIdInOrderByPriorityDesc(scenarioIds)
                .stream()
                .collect(Collectors.groupingBy(
                        SimulationRule::getScenarioId,
                        Collectors.mapping(r -> SimulationRuleResponse.from(r, parseConfig(r)), Collectors.toList())
                ));

        return scenarios.stream()
                .map(s -> ScenarioResponse.from(s, rulesByScenario.getOrDefault(s.getId(), Collections.emptyList())))
                .collect(Collectors.toList());
    }

    @Transactional
    public ScenarioResponse createScenario(String projectId, CreateScenarioRequest request) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + projectId));

        String name = request.getName().trim();
        if (scenarioRepository.existsByProjectIdAndName(projectId, name)) {
            throw new IllegalArgumentException("Scenario already exists: " + name);
        }

        boolean makeDefault = Boolean.TRUE.equals(request.getIsDefault());
        if (makeDefault) {
            clearDefaultFlag(projectId);
        }

        Scenario scenario = new Scenario();
        scenario.setId(IdGenerator.generateScenarioId());
        scenario.setProjectId(projectId);
        scenario.setName(name);
        scenario.setIsDefault(makeDefault);

        Scenario saved = scenarioRepository.save(scenario);
        project.incrementConfigVersion();
        projectRepository.save(project);

        if (makeDefault) {
            snapshotRegistry.getSnapshot(projectId).ifPresent(s -> s.setActiveScenarioName(saved.getName()));
        }

        log.info("Created scenario: id={}, projectId={}, name={}", saved.getId(), projectId, name);
        return ScenarioResponse.from(saved, List.of());
    }

    @Transactional
    public ScenarioResponse activateScenario(String scenarioId) {
        Scenario scenario = scenarioRepository.findById(scenarioId)
                .orElseThrow(() -> new IllegalArgumentException("Scenario not found: " + scenarioId));

        clearDefaultFlag(scenario.getProjectId());
        scenario.setIsDefault(true);
        Scenario saved = scenarioRepository.save(scenario);

        // Hot-switch active scenario in live snapshot if project is running
        snapshotRegistry.getSnapshot(scenario.getProjectId())
                .ifPresent(s -> s.setActiveScenarioName(saved.getName()));

        List<SimulationRuleResponse> rules = ruleRepository.findByScenarioIdOrderByPriorityDesc(scenarioId)
                .stream()
                .map(r -> SimulationRuleResponse.from(r, parseConfig(r)))
                .collect(Collectors.toList());

        log.info("Activated scenario: id={}, name={}", saved.getId(), saved.getName());
        return ScenarioResponse.from(saved, rules);
    }

    @Transactional
    public void deleteScenario(String scenarioId) {
        Scenario scenario = scenarioRepository.findById(scenarioId)
                .orElseThrow(() -> new IllegalArgumentException("Scenario not found: " + scenarioId));
        scenarioRepository.delete(scenario);
        log.info("Deleted scenario: id={}", scenarioId);
    }

    @Transactional
    public SimulationRuleResponse addRule(String scenarioId, CreateSimulationRuleRequest request) {
        Scenario scenario = scenarioRepository.findById(scenarioId)
                .orElseThrow(() -> new IllegalArgumentException("Scenario not found: " + scenarioId));

        SimulationRuleConfig cfg = new SimulationRuleConfig(
                request.getMethod() != null ? request.getMethod().toUpperCase() : "*",
                request.getPathPattern() != null && !request.getPathPattern().isBlank()
                        ? request.getPathPattern().trim() : "*",
                request.getDelayMs() != null ? request.getDelayMs() : 0,
                request.getJitterMs() != null ? request.getJitterMs() : 0,
                request.getFailureRate() != null ? request.getFailureRate() : 0.0,
                request.getFailureStatus() != null ? request.getFailureStatus() : 500,
                request.getFailureBody() != null && !request.getFailureBody().isBlank()
                        ? request.getFailureBody() : "{\"error\": \"Simulated server error\"}",
                Boolean.TRUE.equals(request.getEmptyCollection()),
                request.getRateLimitPerMinute() != null ? request.getRateLimitPerMinute() : 0,
                request.getSeed()
        );

        SimulationRule rule = new SimulationRule();
        rule.setId(IdGenerator.generate("sim"));
        rule.setScenarioId(scenarioId);
        rule.setEndpointId(request.getEndpointId());
        rule.setPriority(request.getPriority() != null ? request.getPriority() : 0);
        rule.setRuleJson(serializeConfig(cfg));
        rule.setEnabled(request.getEnabled() == null || request.getEnabled());

        SimulationRule saved = ruleRepository.save(rule);
        projectRepository.findById(scenario.getProjectId()).ifPresent(p -> {
            p.incrementConfigVersion();
            projectRepository.save(p);
        });

        log.info("Added simulation rule: id={}, scenarioId={}", saved.getId(), scenarioId);
        return SimulationRuleResponse.from(saved, cfg);
    }

    @Transactional
    public SimulationRuleResponse toggleRule(String ruleId) {
        SimulationRule rule = ruleRepository.findById(ruleId)
                .orElseThrow(() -> new IllegalArgumentException("Simulation rule not found: " + ruleId));
        rule.setEnabled(!Boolean.TRUE.equals(rule.getEnabled()));
        SimulationRule saved = ruleRepository.save(rule);
        return SimulationRuleResponse.from(saved, parseConfig(saved));
    }

    @Transactional
    public void deleteRule(String ruleId) {
        SimulationRule rule = ruleRepository.findById(ruleId)
                .orElseThrow(() -> new IllegalArgumentException("Simulation rule not found: " + ruleId));
        ruleRepository.delete(rule);
        log.info("Deleted simulation rule: id={}", ruleId);
    }

    private void clearDefaultFlag(String projectId) {
        List<Scenario> existing = scenarioRepository.findByProjectId(projectId);
        for (Scenario s : existing) {
            if (Boolean.TRUE.equals(s.getIsDefault())) {
                s.setIsDefault(false);
                scenarioRepository.save(s);
            }
        }
    }

    public SimulationRuleConfig parseConfig(SimulationRule rule) {
        if (rule.getRuleJson() == null || rule.getRuleJson().isBlank()) {
            return new SimulationRuleConfig();
        }
        try {
            return objectMapper.readValue(rule.getRuleJson(), SimulationRuleConfig.class);
        } catch (JsonProcessingException e) {
            log.warn("Failed to parse ruleJson for rule {}: {}", rule.getId(), e.getMessage());
            return new SimulationRuleConfig();
        }
    }

    private String serializeConfig(SimulationRuleConfig cfg) {
        try {
            return objectMapper.writeValueAsString(cfg);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize simulation rule config", e);
        }
    }
}
