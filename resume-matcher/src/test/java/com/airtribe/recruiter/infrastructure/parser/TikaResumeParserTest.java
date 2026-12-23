package com.airtribe.recruiter.infrastructure.parser;

import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TikaResumeParserTest {

    private final TikaResumeParser parser = new TikaResumeParser();

    @TempDir
    Path tempDir;

    @Test
    void rejectsZeroByteAndBlankFiles() throws Exception {
        Path empty = tempDir.resolve("empty.txt");
        Files.createFile(empty);
        assertThatThrownBy(() -> parser.parse(empty)).isInstanceOf(ResumeParsingException.class);

        Path blank = tempDir.resolve("blank.txt");
        Files.writeString(blank, "   \n\t  ");
        assertThatThrownBy(() -> parser.parse(blank)).isInstanceOf(ResumeParsingException.class);
    }

    @Test
    void parsesValidTextResume() throws Exception {
        Path valid = tempDir.resolve("alice.txt");
        Files.writeString(valid, "Alice Doe\nSenior Java & Micronaut Engineer\n6 years experience");
        ParsedResume parsed = parser.parse(valid);
        assertThat(parsed.fullText()).contains("Alice Doe");
        assertThat(parsed.sourcePath()).endsWith("alice.txt");
    }
}
