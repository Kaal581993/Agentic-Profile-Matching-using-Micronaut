package com.airtribe.recruiter.service;

import com.airtribe.recruiter.domain.model.IngestionReport;
import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.port.DocumentParserPort;
import com.airtribe.recruiter.domain.port.KeywordIndexPort;
import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.domain.port.ResumeVectorPort;
import com.airtribe.recruiter.entities.CandidateEntity;
import com.airtribe.recruiter.exception.ResumeStorageException;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.parser.ResumeSectionChunker;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.repository.CandidateRepository;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Singleton
public class ResumeIngestionService {

    private static final Logger log = LoggerFactory.getLogger(ResumeIngestionService.class);

    private static final List<String> KNOWN_SKILLS = List.of(
            "java", "kotlin", "python", "javascript", "typescript", "go", "rust",
            "c++", "c#", "f#",
            "spring boot", "spring-boot", "springboot", "spring ai", "micronaut",
            "react.js", "reactjs", "react",
            "node.js", "nodejs", "vue.js", "vuejs", "vue", "next.js", "nextjs", "express.js",
            "kafka", "rabbitmq", "activemq",
            "postgresql", "postgres", "mysql", "oracle", "mssql", "mongodb", "redis", "pgvector",
            "docker", "kubernetes", "k8s", "linux", "git", "maven", "gradle",
            "aws", "azure", "gcp", "terraform",
            "lucene", "langchain4j", "rest", "graphql", "grpc", "sql", "microservices"
    );

    private static final Pattern SKILL_PATTERN = buildSkillPattern(KNOWN_SKILLS);

    private final PathSandboxGuard pathSandboxGuard;
    private final DocumentParserPort documentParserPort;
    private final MetaDataExtractor metaDataExtractor;
    private final ResumeSectionChunker resumeSectionChunker;
    private final CandidateRepository candidateRepository;
    private final KeywordIndexPort keywordIndexPort;
    private final ResumeVectorPort resumeVectorPort;

    public ResumeIngestionService(
            PathSandboxGuard pathSandboxGuard,
            DocumentParserPort documentParserPort,
            MetaDataExtractor metaDataExtractor,
            ResumeSectionChunker resumeSectionChunker,
            CandidateRepository candidateRepository,
            KeywordIndexPort keywordIndexPort,
            ResumeVectorPort resumeVectorPort
    ) {
        this.pathSandboxGuard = pathSandboxGuard;
        this.documentParserPort = documentParserPort;
        this.metaDataExtractor = metaDataExtractor;
        this.resumeSectionChunker = resumeSectionChunker;
        this.candidateRepository = candidateRepository;
        this.keywordIndexPort = keywordIndexPort;
        this.resumeVectorPort = resumeVectorPort;
    }

    public boolean ingestFile(String requestedPath) {
        Path safePath = pathSandboxGuard.resolveSafe(requestedPath);
        ParsedResume parsed = documentParserPort.parse(safePath);

        String rawTextHash = metaDataExtractor.computeSha256(parsed.fullText());
        if (candidateRepository.existsByRawTextHash(rawTextHash)) {
            log.info("Skipping duplicate resume (hash already exists): {}", safePath.getFileName());
            return false;
        }

        double yearsOfExperience = metaDataExtractor.extractYearsOfExperience(parsed.fullText());
        List<String> normalizedSkills = extractNormalizedSkills(parsed.fullText());

        String fallbackName = safePath.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        CandidateEntity candidate = new CandidateEntity();
        candidate.setName(parsed.metadata().getOrDefault("author", fallbackName));
        candidate.setFilepath(safePath.toString());
        candidate.setRawTextHash(rawTextHash);
        candidate.setTotalExperience(yearsOfExperience);
        candidate.setSkills(normalizedSkills);
        candidate.setCreatedAt(Instant.now());

        CandidateEntity saved = candidateRepository.save(candidate);
        String candidateId = saved.getId();

        List<ResumeChunk> chunks = resumeSectionChunker.chunk(
                candidateId,
                parsed.fullText(),
                yearsOfExperience,
                normalizedSkills
        );

        for (ResumeChunk chunk : chunks) {
            keywordIndexPort.indexChunk(chunk);
        }
        resumeVectorPort.indexChunks(chunks);

        log.info("Ingested candidate {} ({} chunks) from {}", candidateId, chunks.size(), safePath.getFileName());
        return true;
    }

    public IngestionReport ingestDirectory(String requestedDirPath) {
        Path safeDir = pathSandboxGuard.resolveSafe(requestedDirPath);

        int ingested = 0;
        int skippedDuplicates = 0;
        List<String> failedFiles = new ArrayList<>();

        try (Stream<Path> paths = Files.list(safeDir)) {
            List<Path> files = paths
                    .filter(Files::isRegularFile)
                    .sorted()
                    .toList();

            for (Path file : files) {
                try {
                    boolean added = ingestFile(file.toString());
                    if (added) {
                        ingested++;
                    } else {
                        skippedDuplicates++;
                    }
                } catch (ResumeParsingException e) {
                    log.warn("Skipping unreadable resume {}: {}", file.getFileName(), e.getMessage());
                    failedFiles.add(file.getFileName().toString());
                } catch (SecurityException e) {
                    log.warn("Blocked unsafe path {}: {}", file, e.getMessage());
                    failedFiles.add(file.getFileName().toString());
                }
            }
        } catch (IOException e) {
            throw new ResumeStorageException("Failed to list directory: " + safeDir, e);
        }

        return new IngestionReport(ingested, skippedDuplicates, failedFiles.size(), failedFiles);
    }

    private static Pattern buildSkillPattern(List<String> skills) {
        String alternation = skills.stream()
                .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));

        return Pattern.compile(
                "(?<![a-zA-Z0-9])(?:" + alternation + ")(?![a-zA-Z0-9])",
                Pattern.CASE_INSENSITIVE
        );
    }

    private List<String> extractNormalizedSkills(String fullText) {
        if (fullText == null || fullText.isBlank()) {
            return List.of();
        }

        Set<String> normalized = new LinkedHashSet<>();
        Matcher matcher = SKILL_PATTERN.matcher(fullText);

        while (matcher.find()) {
            String skill = metaDataExtractor.normalizeSkill(matcher.group());
            if (!skill.isBlank()) {
                normalized.add(skill);
            }
        }

        return List.copyOf(normalized);
    }
}
