package com.airtribe.recruiter.entities;

import io.micronaut.serde.annotation.Serdeable;

import java.io.Serializable;

@Serdeable
public record EvidenceCitation(
        String resumeId,
        String chunkId,
        String sectionName,
        String candidateId,
        String exactQuote,
        boolean verified
) implements Serializable {
}
