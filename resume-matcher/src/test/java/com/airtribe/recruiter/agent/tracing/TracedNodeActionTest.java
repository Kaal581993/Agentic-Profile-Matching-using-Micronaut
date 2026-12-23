package com.airtribe.recruiter.agent.tracing;

import com.airtribe.recruiter.agent.state.MatchingAgentState;
import com.airtribe.recruiter.entities.EventType;
import io.micronaut.context.event.ApplicationEventPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class TracedNodeActionTest {

    @Test
    @SuppressWarnings("unchecked")
    void publishesStartAndEndOrErrorEventsAroundNodeExecution() throws Exception {
        ApplicationEventPublisher<TraceEvent> publisher = Mockito.mock(ApplicationEventPublisher.class);
        TracedNodeAction okNode = TracedNodeAction.wrap("parse_jd", state -> Map.of(MatchingAgentState.RAW_JD, "jd"), publisher);

        okNode.apply(new MatchingAgentState(Map.of(MatchingAgentState.SESSION_ID, "s-1")));

        ArgumentCaptor<TraceEvent> captor = ArgumentCaptor.forClass(TraceEvent.class);
        verify(publisher, times(2)).publishEvent(captor.capture());
        List<TraceEvent> events = captor.getAllValues();
        assertThat(events.get(0).eventType()).isEqualTo(EventType.NODE_START);
        assertThat(events.get(1).eventType()).isEqualTo(EventType.NODE_END);

        ApplicationEventPublisher<TraceEvent> errPub = Mockito.mock(ApplicationEventPublisher.class);
        TracedNodeAction errNode = TracedNodeAction.wrap("bad_node", state -> {
            throw new IllegalStateException("boom");
        }, errPub);

        assertThatThrownBy(() -> errNode.apply(new MatchingAgentState(Map.of(MatchingAgentState.SESSION_ID, "s-2"))))
                .isInstanceOf(IllegalStateException.class);
        verify(errPub, times(2)).publishEvent(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(EventType.ERROR);
    }
}
