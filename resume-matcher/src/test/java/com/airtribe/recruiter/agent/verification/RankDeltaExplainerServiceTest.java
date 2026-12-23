package com.airtribe.recruiter.agent.verification;

import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.RankSnapshot;
import com.airtribe.recruiter.entities.RankedCandidate;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RankDeltaExplainerServiceTest {

    private final RankDeltaExplainerService explainer = new RankDeltaExplainerService();

    @Test
    void explainsSnapshotDiffAndPairwiseMath() {
        RankSnapshot prev = new RankSnapshot(1, "Java 3yrs", List.of(
                new RankedCandidate("c1", 1, 0.80, 0.9, 0.5, 0.9),
                new RankedCandidate("c2", 2, 0.75, 0.8, 0.5, 0.9)
        ));
        RankSnapshot curr = new RankSnapshot(2, "Java+TS 5yrs", List.of(
                new RankedCandidate("c2", 1, 0.88, 1.0, 0.6, 0.9),
                new RankedCandidate("c1", 2, 0.70, 0.7, 0.5, 0.8)
        ));

        String diff = explainer.explainSnapshotDiff(prev, curr);
        assertThat(diff).contains("UP +1").contains("DOWN -1");

        CandidateEvaluation john = new CandidateEvaluation("c2", "r2", "John", 6.0, 1.0, 0.6, 0.88, Round.ROUND_3, Recommendation.HIRE, List.of(), List.of(), List.of(), List.of());
        CandidateEvaluation jane = new CandidateEvaluation("c1", "r1", "Jane", 4.0, 0.7, 0.5, 0.70, Round.ROUND_3, Recommendation.BORDERLINE, List.of(), List.of(), List.of(), List.of());

        String pairwise = explainer.explainPairwise(john, jane, ScoringWeights.defaults(), 5.0);
        assertThat(pairwise).contains("John (0.880) ranked ahead of Jane (0.700)");
    }
}
