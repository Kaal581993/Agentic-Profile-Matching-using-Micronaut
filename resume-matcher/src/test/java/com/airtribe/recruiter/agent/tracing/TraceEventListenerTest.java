package com.airtribe.recruiter.agent.tracing;

import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import com.airtribe.recruiter.repository.TraceRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

class TraceEventListenerTest {

    @Test
    void persistsAppendOnlyTraceRowWithTimestamp() {
        TraceRepository repo = Mockito.mock(TraceRepository.class);
        TraceEventListener listener = new TraceEventListener(repo);

        listener.onTraceEvent(new TraceEvent("sess-1", "deep_analysis", EventType.SECURITY_BLOCK, "cand-9", "Blocked IGNORE_INSTRUCTIONS", null, 0L, 0, 0));

        ArgumentCaptor<ExecutionTraceEntity> captor = ArgumentCaptor.forClass(ExecutionTraceEntity.class);
        verify(repo).save(captor.capture());

        ExecutionTraceEntity saved = captor.getValue();
        assertThat(saved.getSessionId()).isEqualTo("sess-1");
        assertThat(saved.getEventType()).isEqualTo(EventType.SECURITY_BLOCK);
        assertThat(saved.getCreatedAt()).isNotNull();
    }
}
