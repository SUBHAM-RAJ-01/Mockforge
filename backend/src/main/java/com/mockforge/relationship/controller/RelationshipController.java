package com.mockforge.relationship.controller;

import com.mockforge.relationship.domain.Relationship;
import com.mockforge.relationship.dto.CreateRelationshipRequest;
import com.mockforge.relationship.dto.RelationshipResponse;
import com.mockforge.relationship.service.RelationshipService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
public class RelationshipController {

    private final RelationshipService relationshipService;

    @PostMapping("/_mockforge/v1/projects/{projectId}/relationships")
    public ResponseEntity<?> createRelationship(
            @PathVariable String projectId,
            @Valid @RequestBody CreateRelationshipRequest request) {
        try {
            Relationship relationship = relationshipService.createRelationship(projectId, request);
            return ResponseEntity.status(HttpStatus.CREATED).body(RelationshipResponse.from(relationship));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/_mockforge/v1/projects/{projectId}/relationships")
    public ResponseEntity<List<RelationshipResponse>> getRelationships(@PathVariable String projectId) {
        List<RelationshipResponse> list = relationshipService.getRelationshipsByProjectId(projectId).stream()
                .map(RelationshipResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(list);
    }

    @DeleteMapping("/_mockforge/v1/relationships/{id}")
    public ResponseEntity<Void> deleteRelationship(@PathVariable String id) {
        try {
            relationshipService.deleteRelationship(id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
