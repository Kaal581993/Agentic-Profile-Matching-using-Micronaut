package com.airtribe.recruiter.cli;

import com.airtribe.recruiter.api.dto.ChatDtos.ChatTurnResponse;
import com.airtribe.recruiter.service.ChatSessionService;
import io.micronaut.context.annotation.Requires;
import io.micronaut.context.event.ApplicationEventListener;
import io.micronaut.context.event.StartupEvent;
import jakarta.inject.Singleton;

import java.util.List;
import java.util.Scanner;

@Singleton
@Requires(env = "cli")
public class CliChatRunner implements ApplicationEventListener<StartupEvent> {

    private final ChatSessionService chatSessionService;

    public CliChatRunner(ChatSessionService chatSessionService) {
        this.chatSessionService = chatSessionService;
    }

    @Override
    public void onApplicationEvent(StartupEvent event) {
        System.out.println("=== Candidate Matching & Screening Agent (CLI Mode) ===");
        System.out.println("Paste a job description to start, or type 'exit' to quit.");

        try (Scanner scanner = new Scanner(System.in)) {
            if (!scanner.hasNextLine()) {
                return;
            }
            String firstInput = scanner.nextLine().trim();
            if (firstInput.isEmpty() || "exit".equalsIgnoreCase(firstInput)) {
                return;
            }

            ChatTurnResponse turn = chatSessionService.startSession(firstInput);
            String sessionId = turn.sessionId();
            System.out.println("[Session " + sessionId + "] " + turn.reply());

            while (true) {
                System.out.print("\nRecruiter> ");
                if (!scanner.hasNextLine()) {
                    break;
                }
                String line = scanner.nextLine().trim();
                if (line.isEmpty()) {
                    continue;
                }

                ChatTurnResponse response = chatSessionService.handleMessage(sessionId, line, List.of());
                System.out.println("Agent [" + response.intent() + "]> " + response.reply());

                if (!response.interviewQuestions().isEmpty()) {
                    response.interviewQuestions().forEach(q -> System.out.println("  - " + q));
                }
                if ("END_SESSION".equals(response.intent().name())) {
                    break;
                }
            }
        }
    }
}
