package com.airtribe.recruiter.api;

import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import com.airtribe.recruiter.repository.TraceRepository;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.PathVariable;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.validation.Validated;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

@Validated
@Controller("/api/sessions/{sessionId}/trace")
public class TraceController {

    private final TraceRepository traceRepository;

    public TraceController(TraceRepository traceRepository) {
        this.traceRepository = traceRepository;
    }

    @Get
    public List<ExecutionTraceEntity> getSessionTrace(
            @PathVariable @NotBlank(message = "sessionId must not be blank") String sessionId,
            @Nullable @QueryValue EventType eventType
    ) {
        if (eventType != null) {
            return traceRepository.findBySessionIdAndEventTypeOrderByCreatedAtAsc(sessionId, eventType);
        }
        return traceRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }
}
