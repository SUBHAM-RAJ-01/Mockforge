package com.mockforge.relationship.dto;

import com.mockforge.relationship.domain.RelationType;
import com.mockforge.relationship.domain.Relationship;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RelationshipResponse {
    private String id;
    private String sourceResourceId;
    private String targetResourceId;
    private RelationType relationType;
    private String sourceField;
    private String targetField;
    private LocalDateTime createdAt;

    public static RelationshipResponse from(Relationship relationship) {
        RelationshipResponse response = new RelationshipResponse();
        response.setId(relationship.getId());
        response.setSourceResourceId(relationship.getSourceResourceId());
        response.setTargetResourceId(relationship.getTargetResourceId());
        response.setRelationType(relationship.getRelationType());
        response.setSourceField(relationship.getSourceField());
        response.setTargetField(relationship.getTargetField());
        response.setCreatedAt(relationship.getCreatedAt());
        return response;
    }
}
