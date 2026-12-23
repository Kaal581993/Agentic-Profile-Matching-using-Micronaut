package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.agent.state.MatchingAgentState;
import com.airtribe.recruiter.agent.tracing.TraceEvent;
import com.airtribe.recruiter.agent.tracing.TracedNodeAction;
import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Factory;
import io.micronaut.context.event.ApplicationEventPublisher;
import jakarta.inject.Singleton;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncEdgeAction;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@Factory
public class MatchingGraphFactory {

    public static final String NODE_PARSE_JD = "parse_jd";
    public static final String NODE_EXTRACT_REQUIREMENTS = "extract_requirements";
    public static final String NODE_SEARCH_RESUMES = "search_resumes";
    public static final String NODE_RANK_CANDIDATES = "rank_candidates";
    public static final String NODE_GENERATE_REPORT = "generate_report";
    public static final String NODE_HUMAN_FEEDBACK = "human_feedback";

    @Bean
    @Singleton
    public JsonMapper jsonMapper() {
        return JsonMapper.builder().build();
    }

    @Bean
    @Singleton
    public CompiledGraph<MatchingAgentState> matchingAgentGraph(
            ParseNode parseNode,
            ExtractRequirementsNode extractRequirementsNode,
            SearchResumesNode searchResumesNode,
            RankCandidatesNode rankCandidatesNode,
            GenerateReportNode generateReportNode,
            HumanFeedbackNode humanFeedbackNode,
            ApplicationEventPublisher<TraceEvent> eventPublisher
    ) throws GraphStateException {
        StateGraph<MatchingAgentState> graph =
                new StateGraph<>(MatchingAgentState.SCHEMA, MatchingAgentState::new);

        graph.addNode(NODE_PARSE_JD, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_PARSE_JD, parseNode, eventPublisher)));
        graph.addNode(NODE_EXTRACT_REQUIREMENTS, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_EXTRACT_REQUIREMENTS, extractRequirementsNode, eventPublisher)));
        graph.addNode(NODE_SEARCH_RESUMES, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_SEARCH_RESUMES, searchResumesNode, eventPublisher)));
        graph.addNode(NODE_RANK_CANDIDATES, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_RANK_CANDIDATES, rankCandidatesNode, eventPublisher)));
        graph.addNode(NODE_GENERATE_REPORT, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_GENERATE_REPORT, generateReportNode, eventPublisher)));
        graph.addNode(NODE_HUMAN_FEEDBACK, AsyncNodeAction.node_async(
                TracedNodeAction.wrap(NODE_HUMAN_FEEDBACK, humanFeedbackNode, eventPublisher)));

        graph.addEdge(StateGraph.START, NODE_PARSE_JD);

        graph.addConditionalEdges(
                NODE_PARSE_JD,
                AsyncEdgeAction.edge_async(state ->
                        "CLARIFY_JD".equals(state.pendingUserAction().orElse("")) ? "end" : "proceed"
                ),
                Map.of(
                        "proceed", NODE_EXTRACT_REQUIREMENTS,
                        "end", StateGraph.END
                )
        );

        graph.addEdge(NODE_EXTRACT_REQUIREMENTS, NODE_SEARCH_RESUMES);
        graph.addEdge(NODE_SEARCH_RESUMES, NODE_RANK_CANDIDATES);
        graph.addEdge(NODE_RANK_CANDIDATES, NODE_GENERATE_REPORT);
        graph.addEdge(NODE_GENERATE_REPORT, NODE_HUMAN_FEEDBACK);

        graph.addConditionalEdges(
                NODE_HUMAN_FEEDBACK,
                AsyncEdgeAction.edge_async(state -> {
                    String action = state.pendingUserAction().orElse("AWAITING_FEEDBACK");
                    return "REFINING".equals(action) ? "refine" : "end";
                }),
                Map.of(
                        "refine", NODE_EXTRACT_REQUIREMENTS,
                        "end", StateGraph.END
                )
        );

        return graph.compile();
    }
}
