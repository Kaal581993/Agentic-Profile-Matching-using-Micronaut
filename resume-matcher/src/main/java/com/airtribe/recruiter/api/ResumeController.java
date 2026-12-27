package com.airtribe.recruiter.api;

import com.airtribe.recruiter.api.dto.ResumeDtos.CandidateSummary;
import com.airtribe.recruiter.api.dto.ResumeDtos.IngestDirectoryRequest;
import com.airtribe.recruiter.api.dto.ResumeDtos.TextResumeRequest;
import com.airtribe.recruiter.domain.model.IngestionReport;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.entities.CandidateEntity;
import com.airtribe.recruiter.exception.InvalidRequestException;
import com.airtribe.recruiter.exception.ResumeStorageException;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.repository.CandidateRepository;
import com.airtribe.recruiter.service.ResumeIngestionService;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.multipart.CompletedFileUpload;
import io.micronaut.http.server.multipart.MultipartBody;
import io.micronaut.validation.Validated;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Validated
@Controller("/api/resumes")
public class ResumeController {

    private static final Logger log = LoggerFactory.getLogger(ResumeController.class);
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".pdf", ".docx", ".txt", ".md");

    private final ResumeIngestionService resumeIngestionService;
    private final PathSandboxGuard pathSandboxGuard;
    private final CandidateRepository candidateRepository;

    public ResumeController(
            ResumeIngestionService resumeIngestionService,
            PathSandboxGuard pathSandboxGuard,
            CandidateRepository candidateRepository
    ) {
        this.resumeIngestionService = resumeIngestionService;
        this.pathSandboxGuard = pathSandboxGuard;
        this.candidateRepository = candidateRepository;
    }

    @Get
    public List<CandidateSummary> listResumes() {
        return candidateRepository.findAll().stream()
                .sorted(Comparator.comparing(
                        CandidateEntity::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .map(this::toSummary)
                .toList();
    }

    @Post(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA)
    public Mono<IngestionReport> uploadResumes(@Body MultipartBody body) {
        return Flux.from(body)
                .filter(part -> part instanceof CompletedFileUpload)
                .cast(CompletedFileUpload.class)
                .collectList()
                .publishOn(Schedulers.boundedElastic())
                .map(this::processUploads);
    }

    private IngestionReport processUploads(List<CompletedFileUpload> files) {
        if (files == null || files.isEmpty()) {
            throw new InvalidRequestException("At least one resume file is required.");
        }

        int ingested = 0;
        int skippedDuplicates = 0;
        List<String> failedFiles = new ArrayList<>();

        for (CompletedFileUpload file : files) {
            String rawName = (file == null) ? null : file.getFilename();
            String safeBaseName = sanitizeBasename(rawName);
            if (file == null || file.getSize() <= 0 || safeBaseName.isBlank()) {
                failedFiles.add(safeBaseName.isBlank() ? "unnamed-file" : safeBaseName);
                continue;
            }

            if (!hasAllowedExtension(safeBaseName)) {
                log.warn("Rejected unsupported resume extension: {}", safeBaseName);
                failedFiles.add(safeBaseName);
                continue;
            }

            Path savedPath = null;
            boolean createdUniqueCopy = false;
            try {
                Path rootDir = pathSandboxGuard.getRootDir();
                Files.createDirectories(rootDir);

                Path candidatePath = pathSandboxGuard.resolveSafe(safeBaseName);
                String targetName = safeBaseName;
                if (Files.exists(candidatePath)) {
                    targetName = appendShortSuffix(safeBaseName);
                    candidatePath = pathSandboxGuard.resolveSafe(targetName);
                    createdUniqueCopy = true;
                }

                Files.write(candidatePath, file.getBytes());
                savedPath = candidatePath;

                boolean added = resumeIngestionService.ingestFile(targetName);
                if (added) {
                    ingested++;
                } else {
                    skippedDuplicates++;
                    if (createdUniqueCopy) {
                        Files.deleteIfExists(savedPath);
                    }
                }
            } catch (ResumeParsingException | SecurityException | IOException ex) {
                log.warn("Failed to upload/ingest resume {}: {}", safeBaseName, ex.getMessage());
                deleteQuietly(savedPath);
                failedFiles.add(safeBaseName);
            }
        }

        return new IngestionReport(ingested, skippedDuplicates, failedFiles.size(), failedFiles);
    }

    @Post(value = "/text", consumes = MediaType.APPLICATION_JSON)
    public IngestionReport uploadTextResume(@Valid @Body TextResumeRequest request) {
        String slug = request.name().trim()
                .replaceAll("[^a-zA-Z0-9._-]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isBlank()) {
            slug = "pasted-resume";
        }
        String fileName = slug.toLowerCase(Locale.ROOT).endsWith(".txt") ? slug : slug + ".txt";

        Path savedPath = null;
        boolean createdUniqueCopy = false;
        try {
            Path rootDir = pathSandboxGuard.getRootDir();
            Files.createDirectories(rootDir);

            Path candidatePath = pathSandboxGuard.resolveSafe(fileName);
            String targetName = fileName;
            if (Files.exists(candidatePath)) {
                targetName = appendShortSuffix(fileName);
                candidatePath = pathSandboxGuard.resolveSafe(targetName);
                createdUniqueCopy = true;
            }

            Files.writeString(candidatePath, request.content().trim() + "\n", StandardCharsets.UTF_8);
            savedPath = candidatePath;

            boolean added = resumeIngestionService.ingestFile(targetName);
            if (added) {
                return new IngestionReport(1, 0, 0, List.of());
            } else {
                if (createdUniqueCopy) {
                    Files.deleteIfExists(savedPath);
                }
                return new IngestionReport(0, 1, 0, List.of());
            }
        } catch (ResumeParsingException ex) {
            deleteQuietly(savedPath);
            return new IngestionReport(0, 0, 1, List.of(fileName));
        } catch (IOException ex) {
            deleteQuietly(savedPath);
            throw new ResumeStorageException("Failed to persist pasted resume text.", ex);
        }
    }

    @Post("/ingest-dir")
    public IngestionReport ingestDirectory(@Nullable @Valid @Body IngestDirectoryRequest request) {
        String target = (request == null || request.directoryPath() == null || request.directoryPath().isBlank())
                ? "."
                : request.directoryPath().trim();
        return resumeIngestionService.ingestDirectory(target);
    }

    private CandidateSummary toSummary(CandidateEntity entity) {
        return new CandidateSummary(
                entity.getId(),
                entity.getName(),
                entity.getTotalExperience(),
                entity.getSkills(),
                entity.getRawTextHash(),
                entity.getCreatedAt()
        );
    }

    private String sanitizeBasename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "";
        }
        String stripped = originalFilename.replace('\\', '/');
        int lastSlash = stripped.lastIndexOf('/');
        String base = (lastSlash >= 0) ? stripped.substring(lastSlash + 1) : stripped;
        return base.replaceAll("[^a-zA-Z0-9._-]", "_").trim();
    }

    private boolean hasAllowedExtension(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        return ALLOWED_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    private String appendShortSuffix(String filename) {
        String suffix = "-" + UUID.randomUUID().toString().substring(0, 8);
        int dot = filename.lastIndexOf('.');
        if (dot > 0) {
            return filename.substring(0, dot) + suffix + filename.substring(dot);
        }
        return filename + suffix;
    }

    private void deleteQuietly(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
            }
        }
    }
}
