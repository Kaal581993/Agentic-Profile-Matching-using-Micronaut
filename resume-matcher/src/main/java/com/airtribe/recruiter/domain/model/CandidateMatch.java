package com.airtribe.recruiter.domain.model;

import io.micronaut.serde.annotation.Serdeable;

import java.util.List;

@Serdeable
public record CandidateMatch(
        String candidateId,
        double rrfScore,
        List<SearchHit> topChunks
) {
    public CandidateMatch {
        topChunks = (topChunks == null) ? List.of() : List.copyOf(topChunks);
    }
}
