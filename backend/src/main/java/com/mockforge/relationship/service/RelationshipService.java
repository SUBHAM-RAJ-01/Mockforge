package com.mockforge.relationship.service;

import com.mockforge.common.IdGenerator;
import com.mockforge.relationship.domain.RelationType;
import com.mockforge.relationship.domain.Relationship;
import com.mockforge.relationship.dto.CreateRelationshipRequest;
import com.mockforge.relationship.repository.RelationshipRepository;
import com.mockforge.resource.domain.Resource;
import com.mockforge.resource.repository.ResourceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RelationshipService {

    private final RelationshipRepository relationshipRepository;
    private final ResourceRepository resourceRepository;

    @Transactional
    public Relationship createRelationship(String projectId, CreateRelationshipRequest request) {
        Resource source = resourceRepository.findById(request.getSourceResourceId())
                .orElseThrow(() -> new IllegalArgumentException("Source resource not found: " + request.getSourceResourceId()));
        Resource target = resourceRepository.findById(request.getTargetResourceId())
                .orElseThrow(() -> new IllegalArgumentException("Target resource not found: " + request.getTargetResourceId()));

        if (!source.getProjectId().equals(projectId) || !target.getProjectId().equals(projectId)) {
            throw new IllegalArgumentException("Both resources must belong to project: " + projectId);
        }

        String sourceField = request.getSourceField();
        String targetField = request.getTargetField();

        if (request.getRelationType() == RelationType.ONE_TO_MANY) {
            if (sourceField == null || sourceField.isBlank()) {
                sourceField = "id";
            }
            if (targetField == null || targetField.isBlank()) {
                targetField = singularize(source.getSlug()) + "Id";
            }
        } else if (request.getRelationType() == RelationType.MANY_TO_ONE || request.getRelationType() == RelationType.ONE_TO_ONE) {
            if (sourceField == null || sourceField.isBlank()) {
                sourceField = singularize(target.getSlug()) + "Id";
            }
            if (targetField == null || targetField.isBlank()) {
                targetField = "id";
            }
        } else {
            if (sourceField == null || sourceField.isBlank()) {
                sourceField = "id";
            }
            if (targetField == null || targetField.isBlank()) {
                targetField = singularize(source.getSlug()) + "Ids";
            }
        }

        Relationship relationship = new Relationship();
        relationship.setId(IdGenerator.generateRelationshipId());
        relationship.setSourceResourceId(source.getId());
        relationship.setTargetResourceId(target.getId());
        relationship.setRelationType(request.getRelationType());
        relationship.setSourceField(sourceField);
        relationship.setTargetField(targetField);

        Relationship saved = relationshipRepository.save(relationship);
        log.info("Created relationship: id={}, {} -> {} ({})",
                saved.getId(), source.getSlug(), target.getSlug(), saved.getRelationType());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Relationship> getRelationshipsByProjectId(String projectId) {
        return relationshipRepository.findByProjectId(projectId);
    }

    @Transactional
    public void deleteRelationship(String id) {
        Relationship relationship = relationshipRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Relationship not found: " + id));
        relationshipRepository.delete(relationship);
        log.info("Deleted relationship: id={}", id);
    }

    private String singularize(String slug) {
        if (slug != null && slug.endsWith("s") && slug.length() > 1) {
            return slug.substring(0, slug.length() - 1);
        }
        return slug;
    }
}
