package com.airtribe.recruiter.infrastructure.retrieval;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LuceneBm25AdapterTest {

    @Test
    void enforcesTokenizedSkillsJavaVsJavascriptNumericBoundaryAndSymbolEscaping() {
        LuceneBm25Adapter bm25 = new LuceneBm25Adapter(1.2f, 0.75f);

        bm25.indexChunk(new ResumeChunk("cand-java", "j::0", "Skills", "Java Spring Boot microservices", 4.0, List.of("java", "spring boot")));
        bm25.indexChunk(new ResumeChunk("cand-js", "js::0", "Skills", "JavaScript frontend developer", 4.0, List.of("javascript")));
        bm25.indexChunk(new ResumeChunk("cand-29", "c29::0", "Experience", "React UI", 2.9, List.of("react")));
        bm25.indexChunk(new ResumeChunk("cand-30", "c30::0", "Experience", "React UI", 3.0, List.of("react")));
        bm25.indexChunk(new ResumeChunk("cand-31", "c31::0", "Experience", "React UI", 3.1, List.of("react")));
        bm25.indexChunk(new ResumeChunk("cand-cpp", "cpp::0", "Skills", "Embedded C++ systems", 5.0, List.of("c++")));

        // Java must match cand-java and NOT cand-js
        List<String> javaHits = bm25.search("backend", 10, 0.0, List.of("java")).stream()
                .map(SearchHit::candidateId).toList();
        assertThat(javaHits).containsExactly("cand-java");

        // minYears=3.0 excludes 2.9 and includes 3.0 and 3.1
        List<String> reactHits = bm25.search("React", 10, 3.0, List.of("react")).stream()
                .map(SearchHit::candidateId).toList();
        assertThat(reactHits).containsExactlyInAnyOrder("cand-30", "cand-31");

        // C++ query must escape cleanly without ParseException
        List<String> cppHits = bm25.search("C++", 10, 0.0, List.of("c++")).stream()
                .map(SearchHit::candidateId).toList();
        assertThat(cppHits).containsExactly("cand-cpp");
    }
}
