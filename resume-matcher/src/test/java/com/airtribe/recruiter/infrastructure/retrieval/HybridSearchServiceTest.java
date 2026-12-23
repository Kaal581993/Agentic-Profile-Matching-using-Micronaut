package com.airtribe.recruiter.infrastructure.retrieval;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.domain.port.KeywordIndexPort;
import com.airtribe.recruiter.domain.port.ResumeVectorPort;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class HybridSearchServiceTest {

    @Test
    void computesRrfK60WithOneBasedRankingAndDeduplicatesCandidates() {
        KeywordIndexPort bm25 = Mockito.mock(KeywordIndexPort.class);
        ResumeVectorPort vector = Mockito.mock(ResumeVectorPort.class);

        when(bm25.search("java", 30, 2.0, List.of("java"))).thenReturn(List.of(
                new SearchHit("c1", "c1::0", "Java 1", 2.0),
                new SearchHit("c2", "c2::0", "Java 2", 1.5)
        ));
        when(vector.semanticSearch("java", 30, 2.0)).thenReturn(List.of(
                new SearchHit("c2", "c2::0", "Java 2", 0.9),
                new SearchHit("c1", "c1::1", "Java 1b", 0.8)
        ));

        HybridSearchService service = new HybridSearchService(bm25, vector);
        List<CandidateMatch> matches = service.search("java", 2.0, List.of("java"), 10);

        assertThat(matches).hasSize(2);
        // c2::0 appeared in both rank 2 (1/62) and rank 1 (1/61) => highest fused chunk score
        assertThat(matches.get(0).candidateId()).isEqualTo("c2");
        double expectedC2 = (1.0 / 62.0) + (1.0 / 61.0);
        assertThat(matches.get(0).rrfScore()).isCloseTo(expectedC2, org.assertj.core.data.Offset.offset(1e-9));
    }
}
