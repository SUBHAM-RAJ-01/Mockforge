package com.mockforge.simulation.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Rule configuration stored in simulation_rules.rule_json.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SimulationRuleConfig {

    private String method = "*";
    private String pathPattern = "*";
    private int delayMs = 0;
    private int jitterMs = 0;
    private double failureRate = 0.0;
    private int failureStatus = 500;
    private String failureBody = "{\"error\": \"Simulated server error\"}";
    private boolean emptyCollection = false;
    private int rateLimitPerMinute = 0;
    private Long seed;
}
