package com.airtribe.recruiter.service;

import com.airtribe.recruiter.agent.state.MatchingAgentState;
import com.airtribe.recruiter.agent.tools.RecruitmentTools;
import com.airtribe.recruiter.agent.verification.RankDeltaExplainerService;
import com.airtribe.recruiter.api.dto.ChatDtos.ChatTurnResponse;
import com.airtribe.recruiter.domain.model.ComparisonResult;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.entities.RankSnapshot;
import com.airtribe.recruiter.entities.RankedCandidate;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.infrastructure.persistence.PostgresCheckpointStore;
import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import org.bsc.langgraph4j.CompiledGraph;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class ChatSessionServiceTest {

    private CompiledGraph<MatchingAgentState> graph;
    private PostgresCheckpointStore checkpointStore;
    private RecruitmentTools recruitmentTools;
    private RankDeltaExplainerService rankDeltaExplainer;
    private ChatSessionService service;

    @BeforeEach
    void setUp() {
        graph = mock(CompiledGraph.class);
        checkpointStore = mock(PostgresCheckpointStore.class);
        recruitmentTools = mock(RecruitmentTools.class);
        rankDeltaExplainer = mock(RankDeltaExplainerService.class);

        service = new ChatSessionService(
                graph,
                checkpointStore,
                new IntentRouterService(),
                recruitmentTools,
                rankDeltaExplainer
        );
    }

    @AfterEach
    void tearDown() {
        reset(graph, checkpointStore, recruitmentTools, rankDeltaExplainer);
    }

    @Test
    @SuppressWarnings("deprecation")
    void startSession_happyPath_invokesGraphAndSavesCheckpoint() {
        // Arrange
        CandidateEvaluation eval = eval("c1", "Alice", Recommendation.HIRE, 0.90);
        MatchReport report = report("s-1", List.of(eval), "Initial ranking");
        MatchingAgentState state = new MatchingAgentState(Map.of(
                MatchingAgentState.ITERATION_COUNT, 1,
                MatchingAgentState.MATCH_REPORT, report
        ));
        when(graph.invoke(anyMap())).thenReturn(Optional.of(state));

        // Act
        ChatTurnResponse response = service.startSession("Senior Java Engineer with 3+ years experience");

        // Assert
        assertThat(response.sessionId()).isNotBlank();
        assertThat(response.intent()).isEqualTo(UserIntent.NEW_JD_SEARCH);
        assertThat(response.reply()).contains("evaluated 1 candidates");
        verify(checkpointStore).saveCheckpoint(eq(response.sessionId()), eq("session_start"), eq(1), anyMap());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @SuppressWarnings("deprecation")
    void startSession_unhappyBlankJd_throwsWithoutInvokingGraph(String badJd) {
        // Arrange & Act & Assert
        assertThatThrownBy(() -> service.startSession(badJd))
                .isInstanceOf(IllegalArgumentException.class);
        verify(graph, never()).invoke(anyMap());
        verify(checkpointStore, never()).saveCheckpoint(any(), any(), anyInt(), anyMap());
    }

    @Test
    @SuppressWarnings("deprecation")
    void startSession_unhappyEmptyGraphResult_throwsIllegalState() {
        // Arrange
        when(graph.invoke(anyMap())).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> service.startSession("Senior Java Engineer with 3+ years experience"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void handleMessage_compareExplainQuestionsAndEnd_shortCircuitWithoutReRunningGraph() {
        // Arrange
        CandidateEvaluation john = eval("c1", "John", Recommendation.HIRE, 0.90);
        CandidateEvaluation jane = eval("c2", "Jane", Recommendation.BORDERLINE, 0.70);
        JobRequirements reqs = new JobRequirements("Java Dev", List.of("java"), List.of(), 3.0, null, List.of(), ScoringWeights.defaults());
        MatchReport report = report("s-1", List.of(john, jane), "Initial");

        when(checkpointStore.loadLatestCheckpoint("s-1")).thenReturn(Optional.of(new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s-1",
                MatchingAgentState.ITERATION_COUNT, 1,
                MatchingAgentState.JOB_REQUIREMENTS, reqs,
                MatchingAgentState.EVALUATIONS, List.of(john, jane),
                MatchingAgentState.MATCH_REPORT, report
        ))));
        when(recruitmentTools.compareCandidates(List.of("c1", "c2")))
                .thenReturn(new ComparisonResult(true, "Comparison complete.", List.of(), List.of()));
        when(rankDeltaExplainer.explainPairwise(john, jane, ScoringWeights.defaults(), 3.0))
                .thenReturn("John ranked ahead of Jane by +0.200");
        when(recruitmentTools.generateInterviewQuestions("c2"))
                .thenReturn(List.of("Q1", "Q2", "Q3", "Q4", "Q5"));

        // Act
        ChatTurnResponse cmp = service.handleMessage("s-1", "Compare top 2 side by side", List.of());
        ChatTurnResponse exp = service.handleMessage("s-1", "Why did John rank higher than Jane?", List.of());
        ChatTurnResponse qs = service.handleMessage("s-1", "Generate interview questions for the borderline candidate", List.of());
        ChatTurnResponse end = service.handleMessage("s-1", "end session", List.of());

        // Assert
        assertThat(cmp.comparison().success()).isTrue();
        assertThat(exp.reply()).contains("John ranked ahead of Jane");
        assertThat(qs.interviewQuestions()).hasSize(5);
        assertThat(end.intent()).isEqualTo(UserIntent.END_SESSION);
        verify(checkpointStore, never()).saveCheckpoint(any(), any(), anyInt(), anyMap());
    }

    @Test
    @SuppressWarnings("deprecation")
    void handleMessage_refineRequirements_reRunsGraphAndSavesCheckpoint() {
        // Arrange
        MatchReport refinedReport = report("s-1", List.of(eval("c1", "John", Recommendation.HIRE, 0.92)), "c1 UNCHANGED");
        when(checkpointStore.loadLatestCheckpoint("s-1")).thenReturn(Optional.of(new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s-1",
                MatchingAgentState.RAW_JD, "Java dev",
                MatchingAgentState.ITERATION_COUNT, 1,
                MatchingAgentState.CONVERSATION_HISTORY, List.of("User: Java dev")
        ))));
        when(graph.invoke(anyMap())).thenReturn(Optional.of(new MatchingAgentState(Map.of(
                MatchingAgentState.ITERATION_COUNT, 2,
                MatchingAgentState.MATCH_REPORT, refinedReport
        ))));

        // Act
        ChatTurnResponse out = service.handleMessage("s-1", "Actually, also require Docker", List.of());

        // Assert
        assertThat(out.intent()).isEqualTo(UserIntent.REFINE_REQUIREMENTS);
        assertThat(out.iterationCount()).isEqualTo(2);
        assertThat(out.reply()).contains("c1 UNCHANGED");
        verify(checkpointStore).saveCheckpoint(eq("s-1"), eq("refine_requirements"), eq(2), anyMap());
    }

    @Test
    void handleMessage_unhappyEmptyCandidatesForQuestions_returnsGracefulError() {
        // Arrange
        when(checkpointStore.loadLatestCheckpoint("s-1")).thenReturn(Optional.of(new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s-1",
                MatchingAgentState.EVALUATIONS, List.of()
        ))));

        // Act
        ChatTurnResponse out = service.handleMessage("s-1", "Generate interview questions for top candidate", List.of());

        // Assert
        assertThat(out.reply()).isEqualTo("No candidate available.");
        assertThat(out.interviewQuestions()).containsExactly("ERROR: No evaluated candidates available yet.");
        verify(recruitmentTools, never()).generateInterviewQuestions(any());
    }

    @Test
    void getReportAndHandleMessage_unhappyInvalidOrMissingSession_throwExpectedExceptions() {
        // Arrange
        when(checkpointStore.loadLatestCheckpoint("missing")).thenReturn(Optional.empty());
        when(checkpointStore.loadLatestCheckpoint("no-report")).thenReturn(Optional.of(new MatchingAgentState(Map.of())));

        // Act & Assert
        assertThatThrownBy(() -> service.handleMessage("", "hello", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.handleMessage("s-1", " ", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.handleMessage("missing", "compare", List.of()))
                .isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> service.getReport("missing"))
                .isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> service.getReport("no-report"))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void getReport_happyPath_returnsPersistedReport() {
        // Arrange
        MatchReport expected = report("s-1", List.of(), "Initial");
        when(checkpointStore.loadLatestCheckpoint("s-1")).thenReturn(Optional.of(new MatchingAgentState(Map.of(
                MatchingAgentState.MATCH_REPORT, expected,
                MatchingAgentState.CURRENT_RANK_SNAPSHOT, new RankSnapshot(1, "Java", List.of(
                        new RankedCandidate("c1", 1, 0.9, 1.0, 0.5, 1.0)
                ))
        ))));

        // Act
        MatchReport actual = service.getReport("s-1");

        // Assert
        assertThat(actual).isEqualTo(expected);
    }

    private static CandidateEvaluation eval(String id, String name, Recommendation rec, double score) {
        return new CandidateEvaluation(
                id, id, name, 4.0, 0.9, 0.5, score,
                Round.ROUND_3, rec, List.of("Java"), List.of(), List.of(), List.of()
        );
    }

    private static MatchReport report(String sessionId, List<CandidateEvaluation> evals, String delta) {
        return new MatchReport(sessionId, "Java Dev", 10, List.of("c1"), evals, delta, Instant.now());
    }
}
