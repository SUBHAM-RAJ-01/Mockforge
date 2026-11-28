package com.mockforge.simulation.domain;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Scenario entity mapped to 'scenarios' table.
 * Represents a named simulation profile (e.g., default, slow-network, server-error).
 */
@Entity
@Table(name = "scenarios")
@Data
@NoArgsConstructor
public class Scenario {

    @Id
    @Column(nullable = false, length = 50)
    private String id;

    @Column(name = "project_id", nullable = false, length = 50)
    private String projectId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "is_default", nullable = false)
    private Boolean isDefault = false;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
