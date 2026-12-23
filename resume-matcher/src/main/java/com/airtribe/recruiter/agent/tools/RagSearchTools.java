package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.retrieval.HybridSearchService;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import jakarta.inject.Singleton;

import java.util.List;

@Singleton
public class RagSearchTools {

    private static final int DEFAULT_TOP_K = 10;
    private static final int MIN_TOP_K = 1;
    private static final int MAX_TOP_K = 20;

    private final HybridSearchService hybridSearchService;
    private final MetaDataExtractor metaDataExtractor;

    public RagSearchTools(
            HybridSearchService hybridSearchService,
            MetaDataExtractor metaDataExtractor
    ) {
        this.hybridSearchService = hybridSearchService;
        this.metaDataExtractor = metaDataExtractor;
    }

    @Tool("Search indexed resumes using hybrid keyword (BM25) and semantic vector search. "
            + "Returns ranked CandidateMatch records with candidateId, rrfScore, and top matching chunks.")
    public List<CandidateMatch> searchResumes(
            @P("Free-text search query describing the role, responsibilities, or technologies.")
            String query,
            @P("Minimum years of experience required (e.g., 3.0). Use 0 if unspecified.")
            Double minYears,
            @P("List of required skills to filter by (e.g., ['Java', 'React.js', 'C++']). May be empty.")
            List<String> requiredSkills,
            @P("Maximum number of candidates to return (1 to 20, defaults to 10).")
            Integer topK
    ) {
        double safeMinYears = (minYears == null || minYears < 0.0) ? 0.0 : minYears;
        int safeTopK = (topK == null) ? DEFAULT_TOP_K : Math.max(MIN_TOP_K, Math.min(MAX_TOP_K, topK));

        List<String> normalizedSkills = (requiredSkills == null)
                ? List.of()
                : requiredSkills.stream()
                        .map(metaDataExtractor::normalizeSkill)
                        .filter(skill -> !skill.isBlank())
                        .distinct()
                        .toList();

        return hybridSearchService.search(query, safeMinYears, normalizedSkills, safeTopK);
    }
}
