package com.airtribe.recruiter.service;

import com.airtribe.recruiter.domain.model.IngestionReport;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResumeIngestionServiceTest {

    @TempDir
    Path tempDir;

    private CandidateRepository candidateRepository;
    private DocumentParserPort documentParserPort;
    private KeywordIndexPort keywordIndexPort;
    private ResumeVectorPort resumeVectorPort;
    private ResumeIngestionService service;

    @BeforeEach
    void setUp() {
        candidateRepository = mock(CandidateRepository.class);
        documentParserPort = mock(DocumentParserPort.class);
        keywordIndexPort = mock(KeywordIndexPort.class);
        resumeVectorPort = mock(ResumeVectorPort.class);

        when(candidateRepository.save(any(CandidateEntity.class))).thenAnswer(inv -> {
            CandidateEntity entity = inv.getArgument(0);
            if (entity.getId() == null) {
                entity.setId("cand-101");
            }
            return entity;
        });

        service = new ResumeIngestionService(
                new PathSandboxGuard(tempDir.toString()),
                documentParserPort,
                new MetaDataExtractor(),
                new ResumeSectionChunker(),
                candidateRepository,
                keywordIndexPort,
                resumeVectorPort
        );
    }

    @AfterEach
    void tearDown() {
        reset(candidateRepository, documentParserPort, keywordIndexPort, resumeVectorPort);
    }

    @Test
    void ingestFile_happyPath_persistsCandidateAndIndexesChunks() throws Exception {
        // Arrange
        Path file = Files.writeString(tempDir.resolve("alice.txt"), "placeholder");
        String resumeText = "Summary:\nSenior Java & C++ engineer with 5.5 years experience using React.js and PostgreSQL.";
        when(documentParserPort.parse(file.toRealPath()))
                .thenReturn(new ParsedResume(file.toString(), resumeText, Map.of("author", "Alice Doe")));
        when(candidateRepository.existsByRawTextHash(anyString())).thenReturn(false);

        // Act
        boolean ingested = service.ingestFile("alice.txt");

        // Assert
        assertThat(ingested).isTrue();
        ArgumentCaptor<CandidateEntity> captor = ArgumentCaptor.forClass(CandidateEntity.class);
        verify(candidateRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Alice Doe");
        assertThat(captor.getValue().getTotalExperience()).isEqualTo(5.5);
        assertThat(captor.getValue().getSkills()).contains("java", "c++", "react", "postgres");
        verify(keywordIndexPort).indexChunk(any());
        verify(resumeVectorPort).indexChunks(anyList());
    }

    @Test
    void ingestFile_unhappyDuplicateHash_skipsPersistenceAndIndexing() throws Exception {
        // Arrange
        Path file = Files.writeString(tempDir.resolve("dup.txt"), "placeholder");
        when(documentParserPort.parse(file.toRealPath()))
                .thenReturn(new ParsedResume(file.toString(), "Duplicate resume text", Map.of()));
        when(candidateRepository.existsByRawTextHash(anyString())).thenReturn(true);

        // Act
        boolean ingested = service.ingestFile("dup.txt");

        // Assert
        assertThat(ingested).isFalse();
        verify(candidateRepository, never()).save(any());
        verify(keywordIndexPort, never()).indexChunk(any());
        verify(resumeVectorPort, never()).indexChunks(anyList());
    }

    @Test
    void ingestFile_unhappyTraversalAndCorruptFile_throwsWithoutSaving() throws Exception {
        // Arrange
        Path corrupt = Files.writeString(tempDir.resolve("corrupt.pdf"), "bad");
        when(documentParserPort.parse(corrupt.toRealPath())).thenThrow(new ResumeParsingException("Corrupt PDF"));

        // Act & Assert
        assertThatThrownBy(() -> service.ingestFile("../../etc/passwd"))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.ingestFile("corrupt.pdf"))
                .isInstanceOf(ResumeParsingException.class);
        verify(candidateRepository, never()).save(any());
    }

    @Test
    void ingestDirectory_mixedBatch_isolatesCorruptFileAndSkipsDuplicate() throws Exception {
        // Arrange
        Path valid = Files.writeString(tempDir.resolve("01-valid.txt"), "v");
        Path dup = Files.writeString(tempDir.resolve("02-dup.txt"), "d");
        Path bad = Files.writeString(tempDir.resolve("03-bad.pdf"), "b");

        when(documentParserPort.parse(valid.toRealPath()))
                .thenReturn(new ParsedResume(valid.toString(), "4 years Java Micronaut", Map.of()));
        when(documentParserPort.parse(dup.toRealPath()))
                .thenReturn(new ParsedResume(dup.toString(), "4 years Java Micronaut", Map.of()));
        when(documentParserPort.parse(bad.toRealPath()))
                .thenThrow(new ResumeParsingException("Unreadable"));
        when(candidateRepository.existsByRawTextHash(anyString())).thenReturn(false, true);

        // Act
        IngestionReport report = service.ingestDirectory(".");

        // Assert
        assertThat(report.ingestedCount()).isEqualTo(1);
        assertThat(report.skippedDuplicatesCount()).isEqualTo(1);
        assertThat(report.failedCount()).isEqualTo(1);
        assertThat(report.failedFiles()).containsExactly("03-bad.pdf");
    }

    @Test
    void ingestDirectory_unhappyMissingDirectory_throwsResumeStorageException() {
        // Arrange & Act & Assert
        assertThatThrownBy(() -> service.ingestDirectory("non-existent-subdir"))
                .isInstanceOf(ResumeStorageException.class)
                .hasMessageContaining("Failed to list directory");
        verify(candidateRepository, never()).existsByRawTextHash(anyString());
    }
}
