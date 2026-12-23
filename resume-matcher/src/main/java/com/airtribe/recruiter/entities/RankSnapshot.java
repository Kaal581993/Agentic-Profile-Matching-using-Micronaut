package com.airtribe.recruiter.entities;

import io.micronaut.serde.annotation.Serdeable;

import java.io.Serializable;
import java.util.List;

@Serdeable
public record RankSnapshot(
        int iterationNumber,
        String criteriaSummary,
        List<RankedCandidate> orderedCandidates
) implements Serializable {
    public RankSnapshot {
        orderedCandidates = orderedCandidates == null ? List.of() : List.copyOf(orderedCandidates);
    }
}
