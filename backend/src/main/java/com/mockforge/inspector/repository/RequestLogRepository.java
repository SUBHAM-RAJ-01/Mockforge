package com.mockforge.inspector.repository;

import com.mockforge.inspector.domain.RequestLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RequestLogRepository extends JpaRepository<RequestLog, String> {

    List<RequestLog> findByProjectIdOrderByCreatedAtDesc(String projectId, Pageable pageable);

    void deleteByProjectId(String projectId);
}
