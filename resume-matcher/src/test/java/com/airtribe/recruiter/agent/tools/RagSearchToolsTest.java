package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.retrieval.HybridSearchService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RagSearchToolsTest {

    @Test
    void clampsTopKAndNormalizesSkillsBeforeCallingHybridSearch() {
        HybridSearchService hybrid = Mockito.mock(HybridSearchService.class);
        when(hybrid.search("frontend", 3.0, List.of("react", "c++"), 20))
                .thenReturn(List.of(new CandidateMatch("c1", 0.03, List.of(new SearchHit("c1", "c1::0", "React", 0.03)))));

        RagSearchTools tools = new RagSearchTools(hybrid, new MetaDataExtractor());
        List<CandidateMatch> hits = tools.searchResumes("frontend", 3.0, List.of("React.js", "C++", "reactjs"), 99);

        assertThat(hits).hasSize(1);
        verify(hybrid).search("frontend", 3.0, List.of("react", "c++"), 20);
    }
}
