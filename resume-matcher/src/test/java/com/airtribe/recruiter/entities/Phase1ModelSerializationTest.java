package com.airtribe.recruiter.entities;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Phase1ModelSerializationTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void scoringWeightsEnforcesSumToOneAndNonNegative() {
        ScoringWeights defaults = ScoringWeights.defaults();
        assertThat(defaults.mustHaveWeight() + defaults.niceToHaveWeight() + defaults.experienceWeight()).isEqualTo(1.0);

        assertThatThrownBy(() -> new ScoringWeights(0.5, 0.5, 0.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ScoringWeights(-0.1, 0.6, 0.5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void matchReportRoundTripsThroughJson() {
        EvidenceCitation citation = new EvidenceCitation("res-1", "cand-1::0", "Experience", "cand-1", "Built Java services", true);
        CandidateEvaluation eval = new CandidateEvaluation(
                "cand-1", "res-1", "Alice", 5.0, 1.0, 0.5, 0.875,
                Round.ROUND_3, Recommendation.HIRE, List.of("Java"), List.of(), List.of(), List.of(citation)
        );
        MatchReport report = new MatchReport(
                "sess-1", "Senior Java Engineer", 10, List.of("cand-1"), List.of(eval), "Initial ranking", Instant.now()
        );

        String json = mapper.writeValueAsString(report);
        MatchReport restored = mapper.readValue(json, MatchReport.class);

        assertThat(restored.sessionId()).isEqualTo("sess-1");
        assertThat(restored.evaluations()).hasSize(1);
        assertThat(restored.evaluations().get(0).recommendation()).isEqualTo(Recommendation.HIRE);
        assertThat(restored.evaluations().get(0).citations().get(0).verified()).isTrue();
    }
}
