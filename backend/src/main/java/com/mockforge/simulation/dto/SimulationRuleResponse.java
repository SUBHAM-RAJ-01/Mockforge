package com.mockforge.simulation.dto;

import com.mockforge.simulation.domain.SimulationRule;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class SimulationRuleResponse {

    private String id;
    private String scenarioId;
    private String endpointId;
    private int priority;
    private String method;
    private String pathPattern;
    private int delayMs;
    private int jitterMs;
    private double failureRate;
    private int failureStatus;
    private String failureBody;
    private boolean emptyCollection;
    private int rateLimitPerMinute;
    private Long seed;
    private boolean enabled;
    private LocalDateTime createdAt;

    public static SimulationRuleResponse from(SimulationRule r, SimulationRuleConfig cfg) {
        return SimulationRuleResponse.builder()
                .id(r.getId())
                .scenarioId(r.getScenarioId())
                .endpointId(r.getEndpointId())
                .priority(r.getPriority() != null ? r.getPriority() : 0)
                .method(cfg.getMethod())
                .pathPattern(cfg.getPathPattern())
                .delayMs(cfg.getDelayMs())
                .jitterMs(cfg.getJitterMs())
                .failureRate(cfg.getFailureRate())
                .failureStatus(cfg.getFailureStatus())
                .failureBody(cfg.getFailureBody())
                .emptyCollection(cfg.isEmptyCollection())
                .rateLimitPerMinute(cfg.getRateLimitPerMinute())
                .seed(cfg.getSeed())
                .enabled(Boolean.TRUE.equals(r.getEnabled()))
                .createdAt(r.getCreatedAt())
                .build();
    }
}
