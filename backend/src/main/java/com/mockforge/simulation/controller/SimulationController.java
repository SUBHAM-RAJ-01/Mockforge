package com.mockforge.simulation.controller;

import com.mockforge.simulation.dto.CreateScenarioRequest;
import com.mockforge.simulation.dto.CreateSimulationRuleRequest;
import com.mockforge.simulation.dto.ScenarioResponse;
import com.mockforge.simulation.dto.SimulationRuleResponse;
import com.mockforge.simulation.service.SimulationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for managing scenarios and simulation rules.
 */
@RestController
@RequestMapping("/_mockforge/v1")
@RequiredArgsConstructor
public class SimulationController {

    private final SimulationService simulationService;

    @GetMapping("/projects/{projectId}/scenarios")
    public ResponseEntity<List<ScenarioResponse>> listScenarios(@PathVariable String projectId) {
        return ResponseEntity.ok(simulationService.getScenariosByProject(projectId));
    }

    @PostMapping("/projects/{projectId}/scenarios")
    public ResponseEntity<ScenarioResponse> createScenario(
            @PathVariable String projectId,
            @Valid @RequestBody CreateScenarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(simulationService.createScenario(projectId, request));
    }

    @PostMapping("/scenarios/{scenarioId}/activate")
    public ResponseEntity<ScenarioResponse> activateScenario(@PathVariable String scenarioId) {
        return ResponseEntity.ok(simulationService.activateScenario(scenarioId));
    }

    @DeleteMapping("/scenarios/{scenarioId}")
    public ResponseEntity<Void> deleteScenario(@PathVariable String scenarioId) {
        simulationService.deleteScenario(scenarioId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/scenarios/{scenarioId}/rules")
    public ResponseEntity<SimulationRuleResponse> addRule(
            @PathVariable String scenarioId,
            @Valid @RequestBody CreateSimulationRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(simulationService.addRule(scenarioId, request));
    }

    @PatchMapping("/simulation-rules/{ruleId}/toggle")
    public ResponseEntity<SimulationRuleResponse> toggleRule(@PathVariable String ruleId) {
        return ResponseEntity.ok(simulationService.toggleRule(ruleId));
    }

    @DeleteMapping("/simulation-rules/{ruleId}")
    public ResponseEntity<Void> deleteRule(@PathVariable String ruleId) {
        simulationService.deleteRule(ruleId);
        return ResponseEntity.noContent().build();
    }
}
