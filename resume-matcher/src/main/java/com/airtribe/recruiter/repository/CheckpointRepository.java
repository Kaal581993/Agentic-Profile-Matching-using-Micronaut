package com.airtribe.recruiter.repository;

import com.airtribe.recruiter.entities.AgentCheckpointEntity;
import io.micronaut.data.annotation.Repository;
import io.micronaut.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CheckpointRepository extends JpaRepository<AgentCheckpointEntity, String> {
    Optional<AgentCheckpointEntity> findFirstBySessionIdOrderByStepIndexDesc(String sessionId);

    default Optional<AgentCheckpointEntity> findTopBySessionIdOrderByStepIndexDesc(String sessionId) {
        return findFirstBySessionIdOrderByStepIndexDesc(sessionId);
    }

    List<AgentCheckpointEntity> findBySessionIdOrderByStepIndexAsc(String sessionId);
}
