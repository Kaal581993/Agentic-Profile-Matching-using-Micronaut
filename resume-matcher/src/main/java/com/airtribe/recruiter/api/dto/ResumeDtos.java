package com.airtribe.recruiter.api.dto;

import io.micronaut.core.annotation.Introspected;
import io.micronaut.serde.annotation.Serdeable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ResumeDtos {

    private ResumeDtos() {
    }

    @Serdeable
    public record CandidateSummary(
            String id,
            String name,
            double totalExperience,
            List<String> skills,
            String rawTextHash,
            Instant createdAt
    ) {
        public CandidateSummary {
            skills = (skills == null) ? List.of() : List.copyOf(skills);
        }
    }

    @Serdeable
    @Introspected
    public record TextResumeRequest(
            @NotBlank(message = "Candidate or file name is required")
            @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters")
            String name,
            @NotBlank(message = "Resume content is required")
            @Size(min = 20, max = 200_000, message = "Resume content must be between 20 and 200,000 characters")
            String content
    ) {
    }

    @Serdeable
    @Introspected
    public record IngestDirectoryRequest(
            @Size(max = 260, message = "directoryPath must be at most 260 characters")
            String directoryPath
    ) {
    }
}
