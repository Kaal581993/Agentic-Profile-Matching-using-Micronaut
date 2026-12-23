package com.airtribe.recruiter.repository;

import com.airtribe.recruiter.entities.CandidateEntity;
import io.micronaut.data.annotation.Repository;
import io.micronaut.data.jpa.repository.JpaRepository;

import java.util.Optional;

@Repository
public interface CandidateRepository extends JpaRepository<CandidateEntity, String> {
    Optional<CandidateEntity> findByRawTextHash(String rawTextHash);

    boolean existsByRawTextHash(String rawTextHash);
}
