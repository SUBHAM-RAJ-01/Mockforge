package com.mockforge.simulation.dto;

import com.mockforge.simulation.domain.Scenario;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class ScenarioResponse {

    private String id;
    private String projectId;
    private String name;
    private boolean isDefault;
    private List<SimulationRuleResponse> rules;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static ScenarioResponse from(Scenario s, List<SimulationRuleResponse> rules) {
        return ScenarioResponse.builder()
                .id(s.getId())
                .projectId(s.getProjectId())
                .name(s.getName())
                .isDefault(Boolean.TRUE.equals(s.getIsDefault()))
                .rules(rules)
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}
