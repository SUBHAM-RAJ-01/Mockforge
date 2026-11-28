package com.mockforge.simulation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateScenarioRequest {

    @NotBlank(message = "Scenario name is required")
    @Size(max = 100, message = "Scenario name must not exceed 100 characters")
    private String name;

    private Boolean isDefault = false;
}
