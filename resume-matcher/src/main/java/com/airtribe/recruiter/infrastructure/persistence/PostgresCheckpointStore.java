package com.airtribe.recruiter.infrastructure.persistence;

import com.airtribe.recruiter.entities.AgentCheckpointEntity;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.entities.RankSnapshot;
import com.airtribe.recruiter.repository.CheckpointRepository;
import com.airtribe.recruiter.agent.state.MatchingAgentState;
import jakarta.inject.Singleton;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Singleton
public class PostgresCheckpointStore {

    private static final TypeReference<Map<String, Object>> STATE_MAP_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<CandidateEvaluation>> EVAL_LIST_TYPE = new TypeReference<>() {};

    private final CheckpointRepository checkpointRepository;
    private final JsonMapper jsonMapper;

    public PostgresCheckpointStore(
            CheckpointRepository checkpointRepository,
            JsonMapper jsonMapper
    ) {
        this.checkpointRepository = checkpointRepository;
        this.jsonMapper = jsonMapper;
    }

    public AgentCheckpointEntity saveCheckpoint(
            String sessionId,
            String nodeName,
            int stepIndex,
            Map<String, Object> stateData
    ) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId must not be null or blank");
        }

        String stateJson = jsonMapper.writeValueAsString(stateData == null ? Map.of() : stateData);

        AgentCheckpointEntity entity = new AgentCheckpointEntity();
        entity.setSessionId(sessionId);
        entity.setNodeName(nodeName);
        entity.setStepIndex(stepIndex);
        entity.setSerializedStateJson(stateJson);
        entity.setCreatedAt(Instant.now());

        return checkpointRepository.save(entity);
    }

    public Optional<MatchingAgentState> loadLatestCheckpoint(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }

        return checkpointRepository
                .findTopBySessionIdOrderByStepIndexDesc(sessionId)
                .map(entity -> {
                    Map<String, Object> raw = jsonMapper.readValue(entity.getSerializedStateJson(), STATE_MAP_TYPE);
                    Map<String, Object> typed = rehydrateTypes(raw);
                    return new MatchingAgentState(typed);
                });
    }

    private Map<String, Object> rehydrateTypes(Map<String, Object> raw) {
        Map<String, Object> result = new HashMap<>(raw);
        if (result.get(MatchingAgentState.JOB_REQUIREMENTS) != null) {
            result.put(
                    MatchingAgentState.JOB_REQUIREMENTS,
                    jsonMapper.convertValue(result.get(MatchingAgentState.JOB_REQUIREMENTS), JobRequirements.class)
            );
        }
        if (result.get(MatchingAgentState.PREVIOUS_RANK_SNAPSHOT) != null) {
            result.put(
                    MatchingAgentState.PREVIOUS_RANK_SNAPSHOT,
                    jsonMapper.convertValue(result.get(MatchingAgentState.PREVIOUS_RANK_SNAPSHOT), RankSnapshot.class)
            );
        }
        if (result.get(MatchingAgentState.CURRENT_RANK_SNAPSHOT) != null) {
            result.put(
                    MatchingAgentState.CURRENT_RANK_SNAPSHOT,
                    jsonMapper.convertValue(result.get(MatchingAgentState.CURRENT_RANK_SNAPSHOT), RankSnapshot.class)
            );
        }
        if (result.get(MatchingAgentState.MATCH_REPORT) != null) {
            result.put(
                    MatchingAgentState.MATCH_REPORT,
                    jsonMapper.convertValue(result.get(MatchingAgentState.MATCH_REPORT), MatchReport.class)
            );
        }
        if (result.get(MatchingAgentState.EVALUATIONS) != null) {
            result.put(
                    MatchingAgentState.EVALUATIONS,
                    jsonMapper.convertValue(result.get(MatchingAgentState.EVALUATIONS), EVAL_LIST_TYPE)
            );
        }
        return result;
    }
}
