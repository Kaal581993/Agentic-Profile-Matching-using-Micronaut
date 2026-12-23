package com.airtribe.recruiter.api;

import com.airtribe.recruiter.api.dto.ChatDtos.ChatMessageRequest;
import com.airtribe.recruiter.api.dto.ChatDtos.ChatTurnResponse;
import com.airtribe.recruiter.api.dto.ChatDtos.StartSessionRequest;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.service.ChatSessionService;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.PathVariable;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.sse.Event;
import io.micronaut.validation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@Validated
@Controller("/api/sessions")
public class ChatController {

    private final ChatSessionService chatSessionService;

    public ChatController(ChatSessionService chatSessionService) {
        this.chatSessionService = chatSessionService;
    }

    @Post
    public ChatTurnResponse startSession(@Valid @Body StartSessionRequest request) {
        return chatSessionService.startSession(request.jdText());
    }

    @Post("/{sessionId}/message")
    public ChatTurnResponse sendMessage(
            @PathVariable @NotBlank(message = "sessionId must not be blank") String sessionId,
            @Valid @Body ChatMessageRequest request
    ) {
        return chatSessionService.handleMessage(sessionId, request.message(), request.candidateIds());
    }

    @Get("/{sessionId}/report")
    public MatchReport getReport(
            @PathVariable @NotBlank(message = "sessionId must not be blank") String sessionId
    ) {
        return chatSessionService.getReport(sessionId);
    }

    @Get(value = "/{sessionId}/stream", produces = MediaType.TEXT_EVENT_STREAM)
    public Flux<Event<Object>> streamMessage(
            @PathVariable @NotBlank(message = "sessionId must not be blank") String sessionId,
            @QueryValue @NotBlank(message = "message must not be blank")
            @Size(max = 5_000, message = "message must be at most 5,000 characters") String message
    ) {
        return Flux.<Event<Object>>create(sink -> {
            sink.next(Event.of((Object) "Processing turn...").name("status"));
            try {
                ChatTurnResponse response = chatSessionService.handleMessage(sessionId, message, List.of());
                sink.next(Event.of((Object) response).name("result"));
                sink.complete();
            } catch (RuntimeException ex) {
                sink.error(ex);
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
