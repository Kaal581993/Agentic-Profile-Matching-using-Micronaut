package com.airtribe.recruiter.agent.state;

import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MatchingAgentStateTest {

    @Test
    void conversationHistoryPreservesDuplicateEntries() throws Exception {
        StateGraph<MatchingAgentState> graph = new StateGraph<>(MatchingAgentState.SCHEMA, MatchingAgentState::new);
        graph.addNode("step1", AsyncNodeAction.node_async(state -> Map.of(MatchingAgentState.CONVERSATION_HISTORY, "ok")));
        graph.addNode("step2", AsyncNodeAction.node_async(state -> Map.of(MatchingAgentState.CONVERSATION_HISTORY, "ok")));
        graph.addEdge(StateGraph.START, "step1");
        graph.addEdge("step1", "step2");
        graph.addEdge("step2", StateGraph.END);

        CompiledGraph<MatchingAgentState> compiled = graph.compile();
        MatchingAgentState finalState = compiled.invoke(Map.of(MatchingAgentState.SESSION_ID, "s-1")).orElseThrow();

        assertThat(finalState.sessionId()).contains("s-1");
        assertThat(finalState.conversationHistory()).containsExactly("ok", "ok");
        assertThat(finalState.iterationCount()).isZero();
        assertThat(finalState.candidatePoolIds()).isEqualTo(List.of());
    }
}
