package com.airtribe.recruiter.entities;

import io.micronaut.serde.annotation.Serdeable;

import java.io.Serializable;

@Serdeable
public record RankedCandidate(
        String candidateId,
        int rank,
        double totalScore,
        double mustHaveRatio,
        double niceToHaveRatio,
        double experienceScore
) implements Serializable {
}
