package com.airtribe.recruiter.agent.verification;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EvidenceCitation;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GroundingVerifierServiceTest {

    private final GroundingVerifierService verifier = new GroundingVerifierService();

    @Test
    void overridesTamperedScoreAndFlagsHallucinatedQuotes() {
        ResumeChunk chunk = new ResumeChunk("c1", "c1::0", "Experience", "Built Java 21 microservices with Kafka.", 5.0, List.of("java", "kafka"));
        EvidenceCitation valid = new EvidenceCitation("r1", "c1::0", "Experience", "c1", "Built Java 21 microservices", false);
        EvidenceCitation fake = new EvidenceCitation("r1", "c1::0", "Experience", "c1", "Led 50 Rust kernel engineers", true);

        CandidateEvaluation tampered = new CandidateEvaluation(
                "c1", "r1", "Alice", 5.0, 1.0, 0.5, 0.999,
                Round.ROUND_2, Recommendation.HIRE, List.of("Java"), List.of(), List.of(), List.of(valid, fake)
        );

        ScoringWeights w = ScoringWeights.defaults();
        VerificationResult res = verifier.verify(tampered, List.of(chunk), w.mustHaveWeight(), w.niceToHaveWeight(), w.experienceWeight(), 0.8);

        assertThat(res.allCitationsVerified()).isFalse();
        assertThat(res.scoreMathValid()).isFalse();
        assertThat(res.verifiedEvaluation().citations().get(0).verified()).isTrue();
        assertThat(res.verifiedEvaluation().citations().get(1).verified()).isFalse();
        assertThat(res.verifiedEvaluation().weightedScore()).isCloseTo(0.845, org.assertj.core.data.Offset.offset(1e-6));
    }
}
