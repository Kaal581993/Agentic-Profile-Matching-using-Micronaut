package com.airtribe.recruiter.api;

import com.airtribe.recruiter.api.dto.ChatDtos.ChatMessageRequest;
import com.airtribe.recruiter.api.dto.ChatDtos.ChatTurnResponse;
import com.airtribe.recruiter.api.dto.ChatDtos.StartSessionRequest;
import com.airtribe.recruiter.api.dto.ResumeDtos.CandidateSummary;
import com.airtribe.recruiter.api.dto.ResumeDtos.TextResumeRequest;
import com.airtribe.recruiter.domain.model.IngestionReport;
import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import io.micronaut.core.type.Argument;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@MicronautTest(environments = "test")
class RecruiterApiIntegrationTest {

    @Inject
    @Client("/")
    HttpClient client;

    @Test
    void endToEndResumeIngestionScreeningRefinementCompareQuestionsAndAuditTrace() {
        // 1. Ingest two resumes via POST /api/resumes/text (and verify SHA-256 duplicate protection)
        IngestionReport r1 = client.toBlocking().retrieve(
                HttpRequest.POST("/api/resumes/text", new TextResumeRequest(
                        "Alice Senior",
                        "Alice Senior\n6 years experience\nSkills: Java, Micronaut, PostgreSQL, Kafka, Docker\nExperience:\nBuilt high-throughput Java and Micronaut microservices."
                )),
                IngestionReport.class
        );
        assertThat(r1.ingestedCount()).isEqualTo(1);

        IngestionReport dup = client.toBlocking().retrieve(
                HttpRequest.POST("/api/resumes/text", new TextResumeRequest(
                        "Alice Copy",
                        "Alice Senior\n6 years experience\nSkills: Java, Micronaut, PostgreSQL, Kafka, Docker\nExperience:\nBuilt high-throughput Java and Micronaut microservices."
                )),
                IngestionReport.class
        );
        assertThat(dup.skippedDuplicatesCount()).isEqualTo(1);

        IngestionReport r2 = client.toBlocking().retrieve(
                HttpRequest.POST("/api/resumes/text", new TextResumeRequest(
                        "Bob Mid",
                        "Bob Mid\n3.5 years experience\nSkills: Java, React, PostgreSQL\nExperience:\nDeveloped Java backend APIs and React dashboards."
                )),
                IngestionReport.class
        );
        assertThat(r2.ingestedCount()).isEqualTo(1);

        List<CandidateSummary> list = client.toBlocking().retrieve(
                HttpRequest.GET("/api/resumes"),
                Argument.listOf(CandidateSummary.class)
        );
        assertThat(list).hasSizeGreaterThanOrEqualTo(2);

        // 2. Start screening session (Flow 1)
        ChatTurnResponse start = client.toBlocking().retrieve(
                HttpRequest.POST("/api/sessions", new StartSessionRequest(
                        "Senior Java Backend Engineer with 3+ years experience in Java, PostgreSQL, and Kafka."
                )),
                ChatTurnResponse.class
        );
        assertThat(start.sessionId()).isNotBlank();
        assertThat(start.report()).isNotNull();
        assertThat(start.report().evaluations()).isNotEmpty();

        String sessionId = start.sessionId();

        // 3. Compare top 2 candidates (Flow 2)
        ChatTurnResponse compare = client.toBlocking().retrieve(
                HttpRequest.POST("/api/sessions/" + sessionId + "/message",
                        new ChatMessageRequest("Compare the top 2 matches side by side", List.of())),
                ChatTurnResponse.class
        );
        assertThat(compare.intent()).isEqualTo(UserIntent.COMPARE_CANDIDATES);
        assertThat(compare.comparison()).isNotNull();
        assertThat(compare.comparison().success()).isTrue();

        // 4. Explain ranking (Flow 3)
        ChatTurnResponse explain = client.toBlocking().retrieve(
                HttpRequest.POST("/api/sessions/" + sessionId + "/message",
                        new ChatMessageRequest("Why did Alice rank higher than Bob?", List.of())),
                ChatTurnResponse.class
        );
        assertThat(explain.intent()).isEqualTo(UserIntent.EXPLAIN_RANKING);
        assertThat(explain.reply()).contains("ranked ahead of");

        // 5. Iterative refinement (Flow 4)
        ChatTurnResponse refine = client.toBlocking().retrieve(
                HttpRequest.POST("/api/sessions/" + sessionId + "/message",
                        new ChatMessageRequest("Actually, bump minimum experience to 5 years and require Docker", List.of())),
                ChatTurnResponse.class
        );
        assertThat(refine.intent()).isEqualTo(UserIntent.REFINE_REQUIREMENTS);

        // 6. Generate interview questions (Flow 5)
        ChatTurnResponse questions = client.toBlocking().retrieve(
                HttpRequest.POST("/api/sessions/" + sessionId + "/message",
                        new ChatMessageRequest("Generate interview questions for the top candidate", List.of())),
                ChatTurnResponse.class
        );
        assertThat(questions.intent()).isEqualTo(UserIntent.GENERATE_QUESTIONS);
        assertThat(questions.interviewQuestions()).hasSize(5);

        // 7. Fetch persisted report & immutable execution traces
        MatchReport report = client.toBlocking().retrieve(
                HttpRequest.GET("/api/sessions/" + sessionId + "/report"),
                MatchReport.class
        );
        assertThat(report.sessionId()).isEqualTo(sessionId);

        List<ExecutionTraceEntity> traces = client.toBlocking().retrieve(
                HttpRequest.GET("/api/sessions/" + sessionId + "/trace"),
                Argument.listOf(ExecutionTraceEntity.class)
        );
        assertThat(traces).isNotEmpty();

        // 8. Verify RFC-7807 Problem JSON on 404 & 400 validation errors
        assertThatThrownBy(() -> client.toBlocking().exchange(
                HttpRequest.GET("/api/sessions/non-existent-session/report"),
                String.class
        )).isInstanceOfSatisfying(HttpClientResponseException.class, ex -> {
            assertThat(ex.getStatus().getCode()).isEqualTo(HttpStatus.NOT_FOUND.getCode());
            String body = ex.getResponse().getBody(String.class).orElse("");
            assertThat(body.contains("RESOURCE_NOT_FOUND")).isTrue();
        });

        assertThatThrownBy(() -> client.toBlocking().exchange(
                HttpRequest.POST("/api/sessions", new StartSessionRequest("short")),
                String.class
        )).isInstanceOfSatisfying(HttpClientResponseException.class, ex -> {
            assertThat(ex.getStatus().getCode()).isEqualTo(HttpStatus.BAD_REQUEST.getCode());
            String body = ex.getResponse().getBody(String.class).orElse("");
            assertThat(body.contains("VALIDATION_FAILED")).isTrue();
        });
    }
}
