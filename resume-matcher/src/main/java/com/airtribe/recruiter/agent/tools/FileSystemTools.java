package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.port.DocumentParserPort;
import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.infrastructure.security.PromptInjectionSanitizer;
import com.airtribe.recruiter.infrastructure.security.SanitizedText;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

@Singleton
public class FileSystemTools {

    private static final Logger log = LoggerFactory.getLogger(FileSystemTools.class);

    private final PathSandboxGuard pathSandboxGuard;
    private final DocumentParserPort documentParserPort;
    private final PromptInjectionSanitizer sanitizer;

    public FileSystemTools(
            PathSandboxGuard pathSandboxGuard,
            DocumentParserPort documentParserPort,
            PromptInjectionSanitizer sanitizer
    ) {
        this.pathSandboxGuard = pathSandboxGuard;
        this.documentParserPort = documentParserPort;
        this.sanitizer = sanitizer;
    }

    @Tool("List available resume files inside the sandboxed resumes directory or a subdirectory.")
    public List<String> listResumes(
            @P("Optional relative subdirectory path (leave blank or '.' for root).")
            String subDirectory
    ) {
        String target = (subDirectory == null || subDirectory.isBlank()) ? "." : subDirectory.trim();

        try {
            Path safeDir = pathSandboxGuard.resolveSafe(target);
            if (!Files.exists(safeDir) || !Files.isDirectory(safeDir)) {
                return List.of();
            }

            Path rootDir = pathSandboxGuard.getRootDir();
            try (Stream<Path> stream = Files.list(safeDir)) {
                return stream
                        .filter(Files::isRegularFile)
                        .map(path -> rootDir.relativize(path).toString().replace('\\', '/'))
                        .sorted()
                        .toList();
            }
        } catch (SecurityException e) {
            return List.of("ERROR: Access denied — path is outside the resumes sandbox.");
        } catch (IOException e) {
            return List.of("ERROR: Unable to read directory.");
        }
    }

    @Tool("Read and extract clean text from a specific resume file inside the sandbox.")
    public String readResumeFile(
            @P("Relative file path inside the resumes directory (e.g., 'alice.pdf').")
            String filePath
    ) {
        try {
            Path safePath = pathSandboxGuard.resolveSafe(filePath);
            if (!Files.exists(safePath) || !Files.isRegularFile(safePath)) {
                return "ERROR: Resume file not found: " + filePath;
            }

            ParsedResume parsed = documentParserPort.parse(safePath);
            SanitizedText sanitized = sanitizer.sanitize(parsed.fullText());

            if (sanitized.injectionDetected()) {
                log.warn("SECURITY_BLOCK: Prompt injection detected in {} matching rules {}",
                        safePath.getFileName(), sanitized.matchedPatterns());
            }

            String candidateId = safePath.getFileName().toString();
            return sanitizer.wrapUntrustedResume(candidateId, sanitized.cleanText());
        } catch (SecurityException e) {
            return "ERROR: Access denied — requested file path is not allowed.";
        } catch (ResumeParsingException e) {
            return "ERROR: Could not parse resume file: " + filePath;
        } catch (Exception e) {
            return "ERROR: Unexpected error while reading resume file.";
        }
    }

    @Tool("Search for resume filenames matching a case-insensitive substring inside the sandbox.")
    public List<String> searchFileMetadata(
            @P("Case-insensitive filename substring to match (e.g., 'alice' or '.pdf').")
            String namePattern
    ) {
        String needle = (namePattern == null) ? "" : namePattern.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return List.of();
        }

        return listResumes(".").stream()
                .filter(name -> !name.startsWith("ERROR:"))
                .filter(name -> name.toLowerCase(Locale.ROOT).contains(needle))
                .toList();
    }
}
