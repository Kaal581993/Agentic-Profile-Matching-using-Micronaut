package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.model.ComparisonResult;
import com.airtribe.recruiter.domain.model.ComparisonResult.CandidateSnapshot;
import com.airtribe.recruiter.domain.model.ComparisonResult.PairwiseDiff;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EvidenceCitation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.security.PromptInjectionSanitizer;
import com.airtribe.recruiter.infrastructure.security.SanitizedText;
import com.airtribe.recruiter.repository.CandidateEvaluationRepository;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import io.micronaut.context.annotation.Property;
import io.micronaut.retry.annotation.Retryable;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Singleton
public class RecruitmentTools {

    private static final Logger log = LoggerFactory.getLogger(RecruitmentTools.class);
    private static final int MIN_JD_LENGTH = 20;

    private static final List<String> KNOWN_JD_SKILLS = List.of(
            "java", "kotlin", "python", "javascript", "typescript", "go", "rust",
            "c++", "c#", "f#",
            "spring boot", "spring-boot", "springboot", "micronaut", "langchain4j",
            "react.js", "reactjs", "react", "node.js", "nodejs", "vue.js", "vue", "next.js",
            "kafka", "rabbitmq", "postgresql", "postgres", "mysql", "mongodb", "redis", "pgvector",
            "docker", "kubernetes", "k8s", "aws", "azure", "gcp", "terraform",
            "lucene", "rest", "graphql", "grpc", "sql", "microservices"
    );

    private final RecruiterAiAssistant aiAssistant;
    private final CandidateEvaluationRepository evaluationRepository;
    private final PromptInjectionSanitizer sanitizer;
    private final MetaDataExtractor metaDataExtractor;
    private final boolean liveOpenAiEnabled;

    public RecruitmentTools(
            RecruiterAiAssistant aiAssistant,
            CandidateEvaluationRepository evaluationRepository,
            PromptInjectionSanitizer sanitizer,
            MetaDataExtractor metaDataExtractor,
            @Property(name = "langchain4j.open-ai.api-key", defaultValue = "") String apiKey
    ) {
        this.aiAssistant = aiAssistant;
        this.evaluationRepository = evaluationRepository;
        this.sanitizer = sanitizer;
        this.metaDataExtractor = metaDataExtractor;
        this.liveOpenAiEnabled = apiKey != null
                && !apiKey.isBlank()
                && !"demo-key".equalsIgnoreCase(apiKey.trim());
    }

    @Tool("Extract structured job requirements (must-have skills, nice-to-have skills, "
            + "minimum years of experience, role title) from a raw job description.")
    @Retryable(attempts = "2", delay = "500ms")
    public JobRequirements extractRequirements(
            @P("Raw job description text provided by the recruiter.")
            String jdText
    ) {
        if (jdText == null || jdText.trim().length() < MIN_JD_LENGTH) {
            throw new IllegalArgumentException(
                    "Job description is too short or blank. Please provide role title, required skills, "
                            + "and minimum years of experience."
            );
        }

        SanitizedText sanitized = sanitizer.sanitize(jdText);
        if (liveOpenAiEnabled) {
            try {
                JobRequirements llmResult = aiAssistant.extractRequirements(sanitized.cleanText());
                if (llmResult != null) {
                    return llmResult;
                }
            } catch (Exception ex) {
                log.warn("Live LLM requirement extraction failed, using deterministic fallback: {}", ex.getMessage());
            }
        }
        return deterministicExtract(sanitized.cleanText());
    }

    @Tool("Compare two or more evaluated candidates side by side with exact Java-computed "
            + "pairwise sub-score differences and verified evidence citations.")
    public ComparisonResult compareCandidates(
            @P("List of candidate IDs to compare (minimum 2).")
            List<String> candidateIds
    ) {
        if (candidateIds == null || candidateIds.size() < 2) {
            return ComparisonResult.error("Please provide at least 2 candidate IDs to compare.");
        }

        List<CandidateSnapshot> snapshots = new ArrayList<>();
        List<String> missingIds = new ArrayList<>();

        for (String id : candidateIds) {
            if (id == null || id.isBlank()) {
                continue;
            }
            Optional<CandidateEvaluation> evalOpt = evaluationRepository.findByCandidateId(id.trim());
            if (evalOpt.isEmpty()) {
                missingIds.add(id.trim());
                continue;
            }

            CandidateEvaluation eval = evalOpt.get();
            List<EvidenceCitation> verifiedOnly = eval.citations().stream()
                    .filter(EvidenceCitation::verified)
                    .toList();

            snapshots.add(new CandidateSnapshot(
                    eval.candidateId(),
                    eval.mustHaveMatchRatio(),
                    eval.niceToHaveMatchRatio(),
                    eval.yearsOfExperience(),
                    eval.weightedScore(),
                    verifiedOnly
            ));
        }

        if (!missingIds.isEmpty()) {
            return ComparisonResult.error("Candidate evaluation(s) not found for ID(s): " + missingIds);
        }
        if (snapshots.size() < 2) {
            return ComparisonResult.error("Not enough valid candidates found to perform a comparison.");
        }

        List<PairwiseDiff> diffs = new ArrayList<>();
        for (int i = 0; i < snapshots.size(); i++) {
            for (int j = i + 1; j < snapshots.size(); j++) {
                CandidateSnapshot a = snapshots.get(i);
                CandidateSnapshot b = snapshots.get(j);
                diffs.add(new PairwiseDiff(
                        a.candidateId(),
                        b.candidateId(),
                        round(a.mustHaveMatchRatio() - b.mustHaveMatchRatio()),
                        round(a.niceToHaveMatchRatio() - b.niceToHaveMatchRatio()),
                        round(a.yearsOfExperience() - b.yearsOfExperience()),
                        round(a.weightedScore() - b.weightedScore())
                ));
            }
        }

        return new ComparisonResult(true, "Comparison complete.", snapshots, diffs);
    }

    @Tool("Generate 5 targeted technical screening questions for a specific candidate "
            + "based on their strengths, skill gaps, and recommendation verdict.")
    @Retryable(attempts = "2", delay = "500ms")
    public List<String> generateInterviewQuestions(
            @P("The candidate ID to generate screening questions for.")
            String candidateId
    ) {
        if (candidateId == null || candidateId.isBlank()) {
            return List.of("ERROR: Candidate ID must not be blank.");
        }

        Optional<CandidateEvaluation> evalOpt = evaluationRepository.findByCandidateId(candidateId.trim());
        if (evalOpt.isEmpty()) {
            return List.of("ERROR: No evaluation found for candidateId: " + candidateId);
        }

        CandidateEvaluation eval = evalOpt.get();
        String rawContext = """
                Verdict: %s
                Weighted Score: %.2f
                Years of Experience: %.1f
                Must-Have Ratio: %.2f
                Nice-to-Have Ratio: %.2f
                Strengths: %s
                Gaps: %s
                Improvement Suggestions: %s
                """.formatted(
                eval.recommendation(),
                eval.weightedScore(),
                eval.yearsOfExperience(),
                eval.mustHaveMatchRatio(),
                eval.niceToHaveMatchRatio(),
                eval.strengths(),
                eval.gaps(),
                eval.improvementSuggestions()
        );

        SanitizedText sanitized = sanitizer.sanitize(rawContext);
        String safeBlock = sanitizer.wrapUntrustedResume(eval.candidateId(), sanitized.cleanText());

        if (liveOpenAiEnabled) {
            try {
                List<String> questions = aiAssistant.generateInterviewQuestions(safeBlock);
                if (questions != null && !questions.isEmpty()) {
                    return questions;
                }
            } catch (Exception ex) {
                log.warn("Live LLM question generation failed, using deterministic fallback: {}", ex.getMessage());
            }
        }
        return deterministicQuestions(eval);
    }

    private JobRequirements deterministicExtract(String cleanJd) {
        String lower = cleanJd.toLowerCase(Locale.ROOT);
        double minYears = metaDataExtractor.extractYearsOfExperience(cleanJd);

        Set<String> mustHave = new LinkedHashSet<>();
        Set<String> niceToHave = new LinkedHashSet<>();

        int niceIdx = lower.indexOf("nice to have");
        if (niceIdx < 0) {
            niceIdx = lower.indexOf("nice-to-have");
        }
        if (niceIdx < 0) {
            niceIdx = lower.indexOf("preferred");
        }

        String mustSection = niceIdx > 0 ? cleanJd.substring(0, niceIdx) : cleanJd;
        String niceSection = niceIdx > 0 ? cleanJd.substring(niceIdx) : "";

        for (String skill : KNOWN_JD_SKILLS) {
            Pattern p = Pattern.compile("(?<![a-zA-Z0-9])" + Pattern.quote(skill) + "(?![a-zA-Z0-9])", Pattern.CASE_INSENSITIVE);
            if (p.matcher(mustSection).find()) {
                mustHave.add(metaDataExtractor.normalizeSkill(skill));
            } else if (!niceSection.isBlank() && p.matcher(niceSection).find()) {
                niceToHave.add(metaDataExtractor.normalizeSkill(skill));
            }
        }

        String firstLine = cleanJd.split("\\R", 2)[0].trim();
        String roleTitle = firstLine.length() > 80 ? firstLine.substring(0, 80) : firstLine;
        if (roleTitle.isBlank()) {
            roleTitle = "Software Engineer";
        }

        return new JobRequirements(
                roleTitle,
                List.copyOf(mustHave),
                List.copyOf(niceToHave),
                minYears,
                null,
                List.of(),
                ScoringWeights.defaults()
        );
    }

    private List<String> deterministicQuestions(CandidateEvaluation eval) {
        List<String> questions = new ArrayList<>();
        String primaryGap = eval.gaps().isEmpty() ? "system scalability" : eval.gaps().get(0);
        String primaryStrength = eval.strengths().isEmpty() ? "core architecture" : eval.strengths().get(0);

        if (eval.recommendation() == Recommendation.BORDERLINE) {
            questions.add("You show strong fundamentals in " + primaryStrength + "; how would you bridge your current gap in " + primaryGap + "?");
        } else {
            questions.add("Walk through a production system where you applied " + primaryStrength + " under real traffic.");
        }
        questions.add("Given your " + String.format(Locale.ROOT, "%.1f", eval.yearsOfExperience()) + " years of experience, describe the hardest debugging incident you resolved end-to-end.");
        questions.add("How would you design fault-tolerant data pipelines addressing " + primaryGap + "?");
        questions.add("Explain how you test edge cases, boundary inputs, and failure recovery in production services.");
        questions.add("What measurable trade-offs did you make in latency, throughput, or maintainability on your most recent project?");
        return List.copyOf(questions);
    }

    private double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
