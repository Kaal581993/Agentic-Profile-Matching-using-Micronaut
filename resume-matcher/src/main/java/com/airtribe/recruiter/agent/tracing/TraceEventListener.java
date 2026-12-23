package com.airtribe.recruiter.agent.tracing;

import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import com.airtribe.recruiter.repository.TraceRepository;
import io.micronaut.runtime.event.annotation.EventListener;
import jakarta.inject.Singleton;

import java.time.Instant;

@Singleton
public class TraceEventListener {

    private final TraceRepository traceRepository;

    public TraceEventListener(TraceRepository traceRepository) {
        this.traceRepository = traceRepository;
    }

    @EventListener
    public void onTraceEvent(TraceEvent event) {
        ExecutionTraceEntity row = new ExecutionTraceEntity();
        row.setSessionId(event.sessionId());
        row.setNodeName(event.nodeName());
        row.setEventType(event.eventType());
        row.setInputSummary(event.inputSummary());
        row.setOutputSummary(event.outputSummary());
        row.setErrorMessage(event.errorMessage());
        row.setDurationMs(event.durationMs());
        row.setPromptTokens(event.promptTokens());
        row.setCompletionTokens(event.completionTokens());
        row.setCreatedAt(Instant.now());

        // Append-only: always save a new row, never overwrite or delete
        traceRepository.save(row);
    }
}
