package com.mockend.simulation.repository;

import com.mockend.simulation.domain.SimulationRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SimulationRuleRepository extends JpaRepository<SimulationRule, String> {

    List<SimulationRule> findByScenarioIdOrderByPriorityDesc(String scenarioId);

    List<SimulationRule> findByScenarioIdInOrderByPriorityDesc(List<String> scenarioIds);
}
