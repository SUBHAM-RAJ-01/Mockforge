package com.mockforge.relationship.dto;

import com.mockforge.relationship.domain.RelationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreateRelationshipRequest {

    @NotBlank(message = "Source resource ID is required")
    private String sourceResourceId;

    @NotBlank(message = "Target resource ID is required")
    private String targetResourceId;

    @NotNull(message = "Relation type is required")
    private RelationType relationType;

    private String sourceField;
    private String targetField;
}
