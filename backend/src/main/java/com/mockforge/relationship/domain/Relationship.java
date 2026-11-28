package com.mockforge.relationship.domain;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Relationship entity defining associations between two resources in a project.
 */
@Entity
@Table(name = "relationships")
@Data
@NoArgsConstructor
public class Relationship {

    @Id
    @Column(nullable = false, length = 50)
    private String id;

    @Column(name = "source_resource_id", nullable = false, length = 50)
    private String sourceResourceId;

    @Column(name = "target_resource_id", nullable = false, length = 50)
    private String targetResourceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "relation_type", nullable = false)
    private RelationType relationType;

    @Column(name = "source_field", length = 100)
    private String sourceField;

    @Column(name = "target_field", length = 100)
    private String targetField;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
