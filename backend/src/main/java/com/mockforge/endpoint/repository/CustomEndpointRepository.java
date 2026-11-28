package com.mockforge.endpoint.repository;

import com.mockforge.endpoint.domain.CustomEndpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository for CustomEndpoint entity operations.
 */
@Repository
public interface CustomEndpointRepository extends JpaRepository<CustomEndpoint, String> {

    List<CustomEndpoint> findByProjectId(String projectId);

    boolean existsByProjectIdAndMethodAndPath(String projectId, String method, String path);
}
