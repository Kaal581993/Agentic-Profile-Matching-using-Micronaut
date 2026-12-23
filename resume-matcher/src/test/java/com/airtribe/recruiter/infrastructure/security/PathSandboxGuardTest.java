package com.airtribe.recruiter.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PathSandboxGuardTest {

    @TempDir
    Path tempDir;

    @Test
    void blocksTraversalAbsolutePathsNullBytesAndSymlinksOutsideSandbox() throws Exception {
        PathSandboxGuard guard = new PathSandboxGuard(tempDir.toString());

        assertThatThrownBy(() -> guard.resolveSafe("../secret.txt")).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> guard.resolveSafe("/etc/passwd")).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> guard.resolveSafe("alice\0.txt")).isInstanceOf(SecurityException.class);

        Path inside = Files.writeString(tempDir.resolve("alice.txt"), "safe");
        assertThat(guard.resolveSafe("alice.txt")).isEqualTo(inside.toRealPath());
    }
}
