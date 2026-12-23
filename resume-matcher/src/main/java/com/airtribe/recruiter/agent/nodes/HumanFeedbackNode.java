package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.agent.state.MatchingAgentState;
import io.micronaut.context.annotation.Property;
import jakarta.inject.Singleton;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

@Singleton
public class HumanFeedbackNode implements NodeAction<MatchingAgentState> {

    private final int maxFeedbackIterations;

    public HumanFeedbackNode(
            @Property(name = "app.agent.max-feedback-iterations", defaultValue = "10") int maxFeedbackIterations
    ) {
        this.maxFeedbackIterations = maxFeedbackIterations;
    }

    @Override
    public Map<String, Object> apply(MatchingAgentState state) {
        if (state.iterationCount() >= maxFeedbackIterations) {
            return Map.of(
                    MatchingAgentState.PENDING_USER_ACTION, "EXIT",
                    MatchingAgentState.CONVERSATION_HISTORY,
                    "Assistant: Reached maximum refinement iterations (" + maxFeedbackIterations + "). Ending session."
            );
        }

        String action = state.pendingUserAction().orElse("AWAITING_FEEDBACK");
        return Map.of(MatchingAgentState.PENDING_USER_ACTION, action);
    }
}
