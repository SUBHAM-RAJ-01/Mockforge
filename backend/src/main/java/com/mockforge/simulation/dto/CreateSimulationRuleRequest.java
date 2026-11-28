package com.mockforge.simulation.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
public class CreateSimulationRuleRequest {

    private String endpointId;
    private Integer priority = 0;
    private String method = "*";
    private String pathPattern = "*";

    @Min(0)
    @Max(10000)
    private Integer delayMs = 0;

    @Min(0)
    @Max(10000)
    private Integer jitterMs = 0;

    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private Double failureRate = 0.0;

    @Min(400)
    @Max(599)
    private Integer failureStatus = 500;

    private String failureBody = "{\"error\": \"Simulated server error\"}";
    private Boolean emptyCollection = false;

    @Min(0)
    private Integer rateLimitPerMinute = 0;

    private Long seed;
    private Boolean enabled = true;
}
