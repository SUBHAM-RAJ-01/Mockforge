package com.mockforge.relationship.repository;

import com.mockforge.relationship.domain.Relationship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RelationshipRepository extends JpaRepository<Relationship, String> {

    List<Relationship> findBySourceResourceId(String sourceResourceId);

    List<Relationship> findByTargetResourceId(String targetResourceId);

    @Query("SELECT rel FROM Relationship rel WHERE rel.sourceResourceId IN " +
           "(SELECT r.id FROM Resource r WHERE r.projectId = :projectId)")
    List<Relationship> findByProjectId(@Param("projectId") String projectId);
}
