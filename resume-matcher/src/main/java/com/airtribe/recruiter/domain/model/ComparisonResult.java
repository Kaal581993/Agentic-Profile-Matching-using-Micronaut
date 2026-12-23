package com.airtribe.recruiter.domain.model;

import com.airtribe.recruiter.entities.EvidenceCitation;
import io.micronaut.serde.annotation.Serdeable;

import java.util.List;

@Serdeable
public record ComparisonResult(
        boolean success,
        String message,
        List<CandidateSnapshot> candidates,
        List<PairwiseDiff> pairwiseDiffs
) {
    public ComparisonResult {
        candidates = (candidates == null) ? List.of() : List.copyOf(candidates);
        pairwiseDiffs = (pairwiseDiffs == null) ? List.of() : List.copyOf(pairwiseDiffs);
    }

    public static ComparisonResult error(String message) {
        return new ComparisonResult(false, message, List.of(), List.of());
    }

    @Serdeable
    public record CandidateSnapshot(
            String candidateId,
            double mustHaveMatchRatio,
            double niceToHaveMatchRatio,
            double yearsOfExperience,
            double weightedScore,
            List<EvidenceCitation> verifiedCitations
    ) {
        public CandidateSnapshot {
            verifiedCitations = (verifiedCitations == null) ? List.of() : List.copyOf(verifiedCitations);
        }
    }

    @Serdeable
    public record PairwiseDiff(
            String candidateA,
            String candidateB,
            double mustHaveDiff,
            double niceToHaveDiff,
            double experienceDiff,
            double weightedScoreDiff
    ) {
    }
}
