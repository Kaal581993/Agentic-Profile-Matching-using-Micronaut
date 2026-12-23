package com.airtribe.recruiter.domain.model;

import io.micronaut.serde.annotation.Serdeable;

import java.util.List;

@Serdeable
public record IngestionReport(
        int ingestedCount,
        int skippedDuplicatesCount,
        int failedCount,
        List<String> failedFiles
) {
    public IngestionReport {
        failedFiles = (failedFiles == null) ? List.of() : List.copyOf(failedFiles);
    }
}
