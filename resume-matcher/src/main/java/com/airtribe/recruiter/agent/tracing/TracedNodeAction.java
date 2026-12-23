package com.airtribe.recruiter.agent.tracing;

import com.airtribe.recruiter.agent.state.MatchingAgentState;
import io.micronaut.context.event.ApplicationEventPublisher;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;
import java.util.concurrent.TimeUnit;

public class TracedNodeAction implements NodeAction<MatchingAgentState> {

    private final String nodeName;
    private final NodeAction<MatchingAgentState> delegate;
    private final ApplicationEventPublisher<TraceEvent> eventPublisher;

    public TracedNodeAction(
            String nodeName,
            NodeAction<MatchingAgentState> delegate,
            ApplicationEventPublisher<TraceEvent> eventPublisher
    ) {
        this.nodeName = nodeName;
        this.delegate = delegate;
        this.eventPublisher = eventPublisher;
    }

    public static TracedNodeAction wrap(
            String nodeName,
            NodeAction<MatchingAgentState> delegate,
            ApplicationEventPublisher<TraceEvent> eventPublisher
    ) {
        return new TracedNodeAction(nodeName, delegate, eventPublisher);
    }

    @Override
    public Map<String, Object> apply(MatchingAgentState state) throws Exception {
        String sessionId = state.sessionId().orElse("unknown-session");
        String inputSummary = "iteration=" + state.iterationCount()
                + ", poolSize=" + state.candidatePoolIds().size()
                + ", evals=" + state.evaluations().size();

        eventPublisher.publishEvent(TraceEvent.start(sessionId, nodeName, inputSummary));

        long startNanos = System.nanoTime();
        try {
            Map<String, Object> delta = delegate.apply(state);
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

            String outputSummary = (delta == null || delta.isEmpty())
                    ? "updatedKeys=[]"
                    : "updatedKeys=" + delta.keySet();

            eventPublisher.publishEvent(TraceEvent.end(
                    sessionId,
                    nodeName,
                    inputSummary,
                    outputSummary,
                    durationMs,
                    0,
                    0
            ));

            return delta;
        } catch (Exception ex) {
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

            eventPublisher.publishEvent(TraceEvent.error(
                    sessionId,
                    nodeName,
                    inputSummary,
                    ex.getClass().getSimpleName() + ": " + ex.getMessage(),
                    durationMs
            ));
            throw ex;
        }
    }
}
