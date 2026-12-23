package com.airtribe.recruiter.repository;

import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import io.micronaut.data.annotation.Repository;
import io.micronaut.data.jpa.repository.JpaRepository;

import java.util.List;

@Repository
public interface TraceRepository extends JpaRepository<ExecutionTraceEntity, String> {
    List<ExecutionTraceEntity> findBySessionIdOrderByCreatedAtAsc(String sessionId);

    List<ExecutionTraceEntity> findBySessionIdAndEventTypeOrderByCreatedAtAsc(
            String sessionId,
            EventType eventType
    );
}
