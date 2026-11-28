package com.mockforge.simulation.domain;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * SimulationRule entity mapped to 'simulation_rules' table.
 */
@Entity
@Table(name = "simulation_rules")
@Data
@NoArgsConstructor
public class SimulationRule {

    @Id
    @Column(nullable = false, length = 50)
    private String id;

    @Column(name = "endpoint_id", length = 50)
    private String endpointId;

    @Column(name = "scenario_id", length = 50)
    private String scenarioId;

    @Column(nullable = false)
    private Integer priority = 0;

    @Column(name = "rule_json", nullable = false, columnDefinition = "TEXT")
    private String ruleJson;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
