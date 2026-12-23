package com.airtribe.recruiter.infrastructure.persistence;

import com.airtribe.recruiter.agent.state.MatchingAgentState;
import com.airtribe.recruiter.entities.AgentCheckpointEntity;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.repository.CheckpointRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class PostgresCheckpointStoreTest {

    @Test
    void roundTripsStateAndRehydratesTypedRecords() {
        CheckpointRepository repo = Mockito.mock(CheckpointRepository.class);
        JsonMapper mapper = JsonMapper.builder().build();
        PostgresCheckpointStore store = new PostgresCheckpointStore(repo, mapper);

        final AgentCheckpointEntity[] holder = new AgentCheckpointEntity[1];
        when(repo.save(any(AgentCheckpointEntity.class))).thenAnswer(inv -> {
            holder[0] = inv.getArgument(0);
            return holder[0];
        });

        JobRequirements reqs = new JobRequirements("Java Dev", List.of("java"), List.of("kafka"), 3.0, null, List.of(), ScoringWeights.defaults());
        store.saveCheckpoint("sess-42", "rank_candidates", 2, Map.of(
                MatchingAgentState.SESSION_ID, "sess-42",
                MatchingAgentState.ITERATION_COUNT, 2,
                MatchingAgentState.JOB_REQUIREMENTS, reqs
        ));

        when(repo.findTopBySessionIdOrderByStepIndexDesc("sess-42")).thenReturn(Optional.of(holder[0]));

        Optional<MatchingAgentState> loaded = store.loadLatestCheckpoint("sess-42");
        assertThat(loaded).isPresent();
        assertThat(loaded.get().sessionId()).contains("sess-42");
        assertThat(loaded.get().iterationCount()).isEqualTo(2);
        assertThat(loaded.get().jobRequirements()).contains(reqs);
    }
}
