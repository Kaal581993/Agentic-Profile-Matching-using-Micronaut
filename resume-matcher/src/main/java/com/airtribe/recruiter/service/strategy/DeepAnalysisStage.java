package com.airtribe.recruiter.service.strategy;

import com.airtribe.recruiter.agent.tools.RecruiterAiAssistant;
import com.airtribe.recruiter.agent.tracing.TraceEvent;
import com.airtribe.recruiter.agent.verification.GroundingVerifierService;
import com.airtribe.recruiter.agent.verification.VerificationResult;
import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.entities.CandidateEntity;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.entities.EvidenceCitation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.security.PromptInjectionSanitizer;
import com.airtribe.recruiter.infrastructure.security.SanitizedText;
import com.airtribe.recruiter.repository.CandidateEvaluationRepository;
import com.airtribe.recruiter.repository.CandidateRepository;
import io.micronaut.context.annotation.Property;
import io.micronaut.context.event.ApplicationEventPublisher;
import io.micronaut.retry.annotation.Retryable;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

@Singleton
public class DeepAnalysisStage
        implements ScreeningRoundStrategy<DeepAnalysisStage.Input, List<CandidateEvaluation>> {

    private static final Logger log = LoggerFactory.getLogger(DeepAnalysisStage.class);

    public record Input(
            String sessionId,
            JobRequirements requirements,
            List<CandidateMatch> shortlistedMatches,
            double mustHaveWeight,
            double niceToHaveWeight,
            double experienceWeight
    ) {}

    private final RecruiterAiAssistant aiAssistant;
    private final PromptInjectionSanitizer sanitizer;
    private final GroundingVerifierService groundingVerifier;
    private final CandidateEvaluationRepository evaluationRepository;
    private final CandidateRepository candidateRepository;
    private final MetaDataExtractor metaDataExtractor;
    private final ApplicationEventPublisher<TraceEvent> eventPublisher;
    private final boolean liveOpenAiEnabled;

    public DeepAnalysisStage(
            RecruiterAiAssistant aiAssistant,
            PromptInjectionSanitizer sanitizer,
            GroundingVerifierService groundingVerifier,
            CandidateEvaluationRepository evaluationRepository,
            CandidateRepository candidateRepository,
            MetaDataExtractor metaDataExtractor,
            ApplicationEventPublisher<TraceEvent> eventPublisher,
            @Property(name = "langchain4j.open-ai.api-key", defaultValue = "") String apiKey
    ) {
        this.aiAssistant = aiAssistant;
        this.sanitizer = sanitizer;
        this.groundingVerifier = groundingVerifier;
        this.evaluationRepository = evaluationRepository;
        this.candidateRepository = candidateRepository;
        this.metaDataExtractor = metaDataExtractor;
        this.eventPublisher = eventPublisher;
        this.liveOpenAiEnabled = apiKey != null
                && !apiKey.isBlank()
                && !"demo-key".equalsIgnoreCase(apiKey.trim());
    }

    @Override
    public String roundName() {
        return "round_2_deep_analysis";
    }

    @Override
    @Retryable(attempts = "2", delay = "500ms")
    public List<CandidateEvaluation> execute(Input input) {
        if (input == null || input.shortlistedMatches() == null || input.shortlistedMatches().isEmpty()) {
            return List.of();
        }

        List<CandidateEvaluation> verifiedEvaluations = new ArrayList<>();

        for (CandidateMatch match : input.shortlistedMatches()) {
            String rawCombinedText = match.topChunks().stream()
                    .map(hit -> "[chunkId=" + hit.chunkId() + "]\n" + hit.chunkText())
                    .collect(Collectors.joining("\n\n"));

            SanitizedText sanitized = sanitizer.sanitize(rawCombinedText);
            if (sanitized.injectionDetected()) {
                eventPublisher.publishEvent(new TraceEvent(
                        input.sessionId(),
                        roundName(),
                        EventType.SECURITY_BLOCK,
                        "candidateId=" + match.candidateId(),
                        "Blocked patterns: " + sanitized.matchedPatterns(),
                        null, 0L, 0, 0
                ));
            }

            String safeResumeBlock = sanitizer.wrapUntrustedResume(match.candidateId(), sanitized.cleanText());
            CandidateEvaluation rawEval = evaluateWithLlmOrFallback(input.requirements(), match, safeResumeBlock, sanitized.cleanText());

            if (rawEval == null) {
                continue;
            }

            double candidateYears = rawEval.yearsOfExperience();
            double normalizedExpScore = computeExperienceScore(candidateYears, input.requirements().minExperience());

            CandidateEvaluation normalizedEval = new CandidateEvaluation(
                    match.candidateId(),
                    rawEval.resumeId(),
                    rawEval.candidateName(),
                    candidateYears,
                    rawEval.mustHaveMatchRatio(),
                    rawEval.niceToHaveMatchRatio(),
                    rawEval.weightedScore(),
                    Round.ROUND_2,
                    rawEval.recommendation(),
                    rawEval.strengths(),
                    rawEval.gaps(),
                    rawEval.improvementSuggestions(),
                    rawEval.citations()
            );

            List<ResumeChunk> storedChunks = match.topChunks().stream()
                    .map(hit -> new ResumeChunk(
                            hit.candidateId(),
                            hit.chunkId(),
                            "Retrieved",
                            hit.chunkText(),
                            candidateYears,
                            List.of()
                    ))
                    .toList();

            VerificationResult verification = groundingVerifier.verify(
                    normalizedEval,
                    storedChunks,
                    input.mustHaveWeight(),
                    input.niceToHaveWeight(),
                    input.experienceWeight(),
                    normalizedExpScore
            );

            if (!verification.issues().isEmpty()) {
                eventPublisher.publishEvent(new TraceEvent(
                        input.sessionId(),
                        roundName(),
                        EventType.VERIFICATION,
                        "candidateId=" + match.candidateId(),
                        String.join("; ", verification.issues()),
                        null, 0L, 0, 0
                ));
            }

            CandidateEvaluation verified = verification.verifiedEvaluation();
            evaluationRepository.save(verified);
            verifiedEvaluations.add(verified);
        }

        verifiedEvaluations.sort(Comparator
                .comparingDouble(CandidateEvaluation::weightedScore).reversed()
                .thenComparing(Comparator.comparingDouble(CandidateEvaluation::mustHaveMatchRatio).reversed())
                .thenComparing(Comparator.comparingDouble(CandidateEvaluation::yearsOfExperience).reversed())
                .thenComparing(CandidateEvaluation::candidateId));

        return verifiedEvaluations;
    }

    private CandidateEvaluation evaluateWithLlmOrFallback(
            JobRequirements reqs,
            CandidateMatch match,
            String safeResumeBlock,
            String cleanText
    ) {
        if (liveOpenAiEnabled) {
            try {
                String prompt = """
                        Job Requirements:
                        Role: %s
                        Must-Have Skills: %s
                        Nice-to-Have Skills: %s
                        Min Years Experience: %.1f

                        Candidate ID: %s
                        %s
                        """.formatted(
                        reqs.roleTitle(),
                        reqs.mustHaveSkills(),
                        reqs.niceToHaveSkills(),
                        reqs.minExperience(),
                        match.candidateId(),
                        safeResumeBlock
                );
                CandidateEvaluation llmResult = aiAssistant.evaluateCandidate(prompt);
                if (llmResult != null) {
                    return llmResult;
                }
            } catch (Exception ex) {
                log.warn("Live LLM evaluation failed for {}, using deterministic fallback: {}", match.candidateId(), ex.getMessage());
            }
        }
        return deterministicEvaluate(reqs, match, cleanText);
    }

    private CandidateEvaluation deterministicEvaluate(JobRequirements reqs, CandidateMatch match, String cleanText) {
        Optional<CandidateEntity> candOpt = candidateRepository.findById(match.candidateId());
        String candidateName = candOpt.map(CandidateEntity::getName).orElse(match.candidateId());
        double years = candOpt.map(CandidateEntity::getTotalExperience)
                .filter(y -> y > 0.0)
                .orElseGet(() -> metaDataExtractor.extractYearsOfExperience(cleanText));

        String lower = cleanText.toLowerCase(Locale.ROOT);
        List<String> mustHaves = reqs.mustHaveSkills();
        List<String> niceToHaves = reqs.niceToHaveSkills();

        List<String> strengths = new ArrayList<>();
        List<String> gaps = new ArrayList<>();

        int mustMatched = 0;
        for (String skill : mustHaves) {
            String norm = metaDataExtractor.normalizeSkill(skill);
            if (lower.contains(norm) || lower.contains(skill.toLowerCase(Locale.ROOT))) {
                mustMatched++;
                strengths.add("Demonstrated " + skill);
            } else {
                gaps.add("Missing explicit evidence of " + skill);
            }
        }

        int niceMatched = 0;
        for (String skill : niceToHaves) {
            String norm = metaDataExtractor.normalizeSkill(skill);
            if (lower.contains(norm) || lower.contains(skill.toLowerCase(Locale.ROOT))) {
                niceMatched++;
                strengths.add("Nice-to-have skill: " + skill);
            }
        }

        double mustRatio = mustHaves.isEmpty() ? 1.0 : (double) mustMatched / mustHaves.size();
        double niceRatio = niceToHaves.isEmpty() ? 0.5 : (double) niceMatched / niceToHaves.size();
        double expScore = computeExperienceScore(years, reqs.minExperience());
        double weighted = reqs.scoringWeights().mustHaveWeight() * mustRatio
                + reqs.scoringWeights().niceToHaveWeight() * niceRatio
                + reqs.scoringWeights().experienceWeight() * expScore;

        List<EvidenceCitation> citations = new ArrayList<>();
        if (!match.topChunks().isEmpty()) {
            SearchHit hit = match.topChunks().get(0);
            String quote = hit.chunkText().lines().filter(l -> !l.isBlank()).findFirst().orElse(hit.chunkText());
            if (quote.length() > 140) {
                quote = quote.substring(0, 140).trim();
            }
            citations.add(new EvidenceCitation(
                    match.candidateId(),
                    hit.chunkId(),
                    "Retrieved",
                    match.candidateId(),
                    quote,
                    true
            ));
        }

        List<String> suggestions = gaps.isEmpty()
                ? List.of()
                : List.of("Validate hands-on depth in: " + String.join(", ", gaps));

        return new CandidateEvaluation(
                match.candidateId(),
                match.candidateId(),
                candidateName,
                years,
                mustRatio,
                niceRatio,
                weighted,
                Round.ROUND_2,
                Recommendation.BORDERLINE,
                strengths,
                gaps,
                suggestions,
                citations
        );
    }

    public static double computeExperienceScore(double candidateYears, double minYears) {
        if (candidateYears <= 0.0) {
            return minYears <= 0.0 ? 1.0 : 0.0;
        }
        if (minYears <= 0.0) {
            return 1.0;
        }
        return Math.min(1.0, candidateYears / Math.max(1.0, minYears));
    }
}
