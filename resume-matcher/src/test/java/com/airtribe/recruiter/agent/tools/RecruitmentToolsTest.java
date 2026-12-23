package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.model.ComparisonResult;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EvidenceCitation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.security.PromptInjectionSanitizer;
import com.airtribe.recruiter.repository.InMemoryCandidateEvaluationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RecruitmentToolsTest {

    @Test
    void comparesCandidatesDeterministicallyAndGeneratesQuestionsInFallbackMode() {
        InMemoryCandidateEvaluationRepository repo = new InMemoryCandidateEvaluationRepository();
        repo.save(new CandidateEvaluation(
                "c1", "r1", "Alice", 6.0, 1.0, 0.5, 0.875,
                Round.ROUND_3, Recommendation.HIRE,
                List.of("Java"), List.of(), List.of(),
                List.of(new EvidenceCitation("r1", "c1::0", "Experience", "c1", "Java 21", true),
                        new EvidenceCitation("r1", "c1::0", "Experience", "c1", "Fake quote", false))
        ));
        repo.save(new CandidateEvaluation(
                "c2", "r2", "Bob", 3.5, 0.5, 0.5, 0.575,
                Round.ROUND_3, Recommendation.BORDERLINE,
                List.of("React"), List.of("Kafka"), List.of("Probe Kafka"),
                List.of()
        ));

        RecruiterAiAssistant mockAi = Mockito.mock(RecruiterAiAssistant.class);
        RecruitmentTools tools = new RecruitmentTools(
                mockAi, repo, new PromptInjectionSanitizer(), new MetaDataExtractor(), "demo-key"
        );

        JobRequirements reqs = tools.extractRequirements("Senior Backend Engineer with 4+ years in Java, PostgreSQL, and Kafka.");
        assertThat(reqs.mustHaveSkills()).contains("java", "postgres", "kafka");
        assertThat(reqs.minExperience()).isEqualTo(4.0);

        ComparisonResult cmp = tools.compareCandidates(List.of("c1", "c2"));
        assertThat(cmp.success()).isTrue();
        assertThat(cmp.candidates().get(0).verifiedCitations()).hasSize(1);
        assertThat(cmp.pairwiseDiffs().get(0).weightedScoreDiff()).isCloseTo(0.3, org.assertj.core.data.Offset.offset(1e-6));

        List<String> questions = tools.generateInterviewQuestions("c2");
        assertThat(questions).hasSize(5);
        assertThat(questions.get(0)).contains("Kafka");
    }
}
