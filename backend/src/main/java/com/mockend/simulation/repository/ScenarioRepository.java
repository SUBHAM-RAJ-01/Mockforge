package com.mockend.simulation.repository;

import com.mockend.simulation.domain.Scenario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ScenarioRepository extends JpaRepository<Scenario, String> {

    List<Scenario> findByProjectId(String projectId);

    boolean existsByProjectIdAndName(String projectId, String name);
}
