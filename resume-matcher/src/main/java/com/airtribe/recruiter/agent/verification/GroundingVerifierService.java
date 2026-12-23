package com.airtribe.recruiter.agent.verification;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EvidenceCitation;
import jakarta.inject.Singleton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Singleton
public class GroundingVerifierService {

    private static final double SCORE_TOLERANCE = 1e-3;

    public VerificationResult verify(
            CandidateEvaluation evaluation,
            List<ResumeChunk> candidateChunks,
            double mustHaveWeight,
            double niceToHaveWeight,
            double experienceWeight,
            double experienceScore
    ) {
        List<String> issues = new ArrayList<>();

        List<EvidenceCitation> verifiedCitations = verifyCitations(
                evaluation.citations(),
                candidateChunks,
                issues
        );
        boolean allCitationsVerified = verifiedCitations.stream()
                .allMatch(EvidenceCitation::verified);

        double expectedScore = computeWeightedScore(
                mustHaveWeight, evaluation.mustHaveMatchRatio(),
                niceToHaveWeight, evaluation.niceToHaveMatchRatio(),
                experienceWeight, experienceScore
        );
        boolean scoreMathValid = verifyScoreMath(evaluation.weightedScore(), expectedScore, issues);

        CandidateEvaluation verifiedEvaluation = new CandidateEvaluation(
                evaluation.candidateId(),
                evaluation.resumeId(),
                evaluation.candidateName(),
                evaluation.yearsOfExperience(),
                evaluation.mustHaveMatchRatio(),
                evaluation.niceToHaveMatchRatio(),
                expectedScore,
                evaluation.roundReached(),
                evaluation.recommendation(),
                evaluation.strengths(),
                evaluation.gaps(),
                evaluation.improvementSuggestions(),
                verifiedCitations
        );

        return new VerificationResult(
                verifiedEvaluation,
                allCitationsVerified,
                scoreMathValid,
                issues
        );
    }

    public List<EvidenceCitation> verifyCitations(
            List<EvidenceCitation> rawCitations,
            List<ResumeChunk> candidateChunks,
            List<String> issues
    ) {
        if (rawCitations == null || rawCitations.isEmpty()) {
            return List.of();
        }

        Map<String, String> normalizedChunkById = (candidateChunks == null ? List.<ResumeChunk>of() : candidateChunks)
                .stream()
                .collect(Collectors.toMap(
                        ResumeChunk::chunkId,
                        chunk -> normalizeText(chunk.text()),
                        (existing, replacement) -> existing
                ));

        List<EvidenceCitation> result = new ArrayList<>(rawCitations.size());

        for (EvidenceCitation citation : rawCitations) {
            String normalizedQuote = normalizeText(citation.exactQuote());
            boolean verified = false;

            if (!normalizedQuote.isBlank()) {
                if (citation.chunkId() != null && !citation.chunkId().isBlank()) {
                    String targetText = normalizedChunkById.get(citation.chunkId());
                    if (targetText != null && targetText.contains(normalizedQuote)) {
                        verified = true;
                    }
                }

                if (!verified) {
                    for (String chunkText : normalizedChunkById.values()) {
                        if (chunkText.contains(normalizedQuote)) {
                            verified = true;
                            break;
                        }
                    }
                }
            }

            if (!verified) {
                issues.add("Unverified citation quote for chunkId=" + citation.chunkId()
                        + ": \"" + citation.exactQuote() + "\"");
            }

            result.add(new EvidenceCitation(
                    citation.resumeId(),
                    citation.chunkId(),
                    citation.sectionName(),
                    citation.candidateId(),
                    citation.exactQuote(),
                    verified
            ));
        }

        return result;
    }

    public double computeWeightedScore(
            double mustHaveWeight, double mustHaveRatio,
            double niceToHaveWeight, double niceToHaveRatio,
            double experienceWeight, double experienceScore
    ) {
        return (mustHaveWeight * mustHaveRatio)
                + (niceToHaveWeight * niceToHaveRatio)
                + (experienceWeight * experienceScore);
    }

    public boolean verifyScoreMath(double reportedScore, double expectedScore, List<String> issues) {
        double diff = Math.abs(reportedScore - expectedScore);
        if (diff > SCORE_TOLERANCE) {
            issues.add(String.format(
                    Locale.ROOT,
                    "Score mismatch: LLM reported %.4f, deterministic expected %.4f (diff=%.4f)",
                    reportedScore, expectedScore, diff
            ));
            return false;
        }
        return true;
    }

    private String normalizeText(String input) {
        if (input == null) {
            return "";
        }
        return input
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }
}
