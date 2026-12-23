package com.airtribe.recruiter.domain.model;

import io.micronaut.serde.annotation.Serdeable;

import java.util.List;

@Serdeable
public record SearchHit(
        String candidateId,
        String chunkId,
        String chunkText,
        double score
) {
}
