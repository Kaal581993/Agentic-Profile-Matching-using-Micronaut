package com.airtribe.recruiter.infrastructure.parser;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResumeSectionChunkerTest {

    private final ResumeSectionChunker chunker = new ResumeSectionChunker();

    @Test
    void splitsBySectionsAndRespectsSlidingWindowForLongSections() {
        StringBuilder longExp = new StringBuilder("Experience:\n");
        for (int i = 0; i < 650; i++) {
            longExp.append("microservice").append(i).append(' ');
        }
        String resume = "Summary:\nBackend developer.\n\n" + longExp + "\n\nSkills:\nJava, Micronaut";

        List<ResumeChunk> chunks = chunker.chunk("cand-1", resume, 5.0, List.of("java", "micronaut"));

        assertThat(chunks.size()).isGreaterThanOrEqualTo(4);
        assertThat(chunks.get(0).sectionName()).isEqualTo("Summary");
        assertThat(chunks.get(0).chunkId()).isEqualTo("cand-1::0");
        assertThat(chunks.get(1).sectionName()).isEqualTo("Experience");
        assertThat(chunks.get(2).sectionName()).isEqualTo("Experience");
        assertThat(chunks.get(chunks.size() - 1).sectionName()).isEqualTo("Skills");
    }
}
