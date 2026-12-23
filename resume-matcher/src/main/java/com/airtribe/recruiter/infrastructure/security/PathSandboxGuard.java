package com.airtribe.recruiter.infrastructure.security;

import io.micronaut.context.annotation.Property;
import jakarta.inject.Singleton;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

@Singleton
public class PathSandboxGuard {

    private final Path rootDir;

    public PathSandboxGuard(
            @Property(name = "app.agent.resumes-root-dir", defaultValue = "./data/resumes") String rootDirPath
    ) {
        this.rootDir = Path.of(rootDirPath).toAbsolutePath().normalize();
    }

    public Path resolveSafe(String requestedPath) {
        if (requestedPath == null || requestedPath.isBlank() || requestedPath.indexOf('\0') >= 0) {
            throw new SecurityException("Invalid path: null, blank, or contains null byte.");
        }

        try {
            Path candidate = rootDir.resolve(requestedPath).toAbsolutePath().normalize();
            if (!candidate.startsWith(rootDir)) {
                throw new SecurityException("Path escapes sandbox root: " + requestedPath);
            }

            if (Files.exists(rootDir) && Files.exists(candidate)) {
                Path realRoot = rootDir.toRealPath();
                Path realCandidate = candidate.toRealPath();
                if (!realCandidate.startsWith(realRoot)) {
                    throw new SecurityException("Symlink escapes sandbox root: " + requestedPath);
                }
                return realCandidate;
            }

            return candidate;
        } catch (InvalidPathException | IOException e) {
            throw new SecurityException("Failed to safely resolve path: " + requestedPath, e);
        }
    }

    public Path getRootDir() {
        return rootDir;
    }
}
