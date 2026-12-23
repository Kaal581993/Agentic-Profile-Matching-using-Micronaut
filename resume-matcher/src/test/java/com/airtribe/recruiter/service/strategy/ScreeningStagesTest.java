package com.airtribe.recruiter.service.strategy;

import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.repository.InMemoryCandidateEvaluationRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ScreeningStagesTest {

    @Test
    void finalDecisionAppliesDeterministicHireBorderlineNoHireThresholds() {
        FinalDecisionStage stage = new FinalDecisionStage(new InMemoryCandidateEvaluationRepository());

        CandidateEvaluation hire = new CandidateEvaluation("c1", "r1", "A", 5.0, 0.9, 0.5, 0.86, Round.ROUND_2, Recommendation.NO_HIRE, List.of(), List.of(), List.of(), List.of());
        CandidateEvaluation border = new CandidateEvaluation("c2", "r2", "B", 3.0, 0.65, 0.8, 0.79, Round.ROUND_2, Recommendation.NO_HIRE, List.of(), List.of(), List.of(), List.of());
        CandidateEvaluation noHire = new CandidateEvaluation("c3", "r3", "C", 1.0, 0.4, 0.5, 0.54, Round.ROUND_2, Recommendation.HIRE, List.of(), List.of(), List.of(), List.of());

        List<CandidateEvaluation> result = stage.execute(List.of(hire, border, noHire));
        assertThat(result.get(0).recommendation()).isEqualTo(Recommendation.HIRE);
        assertThat(result.get(1).recommendation()).isEqualTo(Recommendation.BORDERLINE);
        assertThat(result.get(1).improvementSuggestions()).isNotEmpty();
        assertThat(result.get(2).recommendation()).isEqualTo(Recommendation.NO_HIRE);
    }
}
