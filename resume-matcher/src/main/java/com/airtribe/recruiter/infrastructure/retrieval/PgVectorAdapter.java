package com.airtribe.recruiter.infrastructure.retrieval;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.domain.port.ResumeVectorPort;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import io.micronaut.context.annotation.Property;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Singleton
public class PgVectorAdapter implements ResumeVectorPort {

    private static final Logger log = LoggerFactory.getLogger(PgVectorAdapter.class);
    private static final int FALLBACK_DIMENSION = 128;

    private final EmbeddingStore<TextSegment> embeddingStore;
    private final Optional<EmbeddingModel> embeddingModel;
    private final boolean liveOpenAiEnabled;

    public PgVectorAdapter(
            EmbeddingStore<TextSegment> embeddingStore,
            Optional<EmbeddingModel> embeddingModel,
            @Property(name = "langchain4j.open-ai.api-key", defaultValue = "") String apiKey
    ) {
        this.embeddingStore = embeddingStore;
        this.embeddingModel = embeddingModel;
        this.liveOpenAiEnabled = apiKey != null
                && !apiKey.isBlank()
                && !"demo-key".equalsIgnoreCase(apiKey.trim());
    }

    @Override
    public void indexChunks(List<ResumeChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return;
        }

        List<TextSegment> segments = new ArrayList<>(chunks.size());
        for (ResumeChunk chunk : chunks) {
            Metadata metadata = new Metadata()
                    .put("candidate_id", chunk.candidateId())
                    .put("chunk_id", chunk.chunkId())
                    .put("section_name", chunk.sectionName())
                    .put("years", chunk.yearsOfExperience());
            segments.add(TextSegment.from(chunk.text(), metadata));
        }

        List<Embedding> embeddings = embedSegments(segments);
        embeddingStore.addAll(embeddings, segments);
    }

    @Override
    public List<SearchHit> semanticSearch(String query, int topK, double minYears) {
        if (query == null || query.isBlank() || topK <= 0) {
            return List.of();
        }

        Embedding queryEmbedding = embedQuery(query.trim());
        EmbeddingSearchRequest.EmbeddingSearchRequestBuilder builder = EmbeddingSearchRequest.builder()
                .queryEmbedding(queryEmbedding)
                .maxResults(topK);

        if (minYears > 0) {
            builder.filter(MetadataFilterBuilder.metadataKey("years").isGreaterThanOrEqualTo(minYears));
        }

        EmbeddingSearchResult<TextSegment> result = embeddingStore.search(builder.build());
        if (result == null || result.matches() == null || result.matches().isEmpty()) {
            return List.of();
        }

        return result.matches().stream()
                .map(this::toSearchHit)
                .toList();
    }

    private SearchHit toSearchHit(EmbeddingMatch<TextSegment> match) {
        TextSegment segment = match.embedded();
        Metadata meta = segment != null ? segment.metadata() : new Metadata();
        String candidateId = meta.containsKey("candidate_id") ? meta.getString("candidate_id") : "";
        String chunkId = meta.containsKey("chunk_id") ? meta.getString("chunk_id") : match.embeddingId();
        String text = segment != null ? segment.text() : "";
        double score = match.score() != null ? match.score() : 0.0;
        return new SearchHit(candidateId, chunkId, text, score);
    }

    private List<Embedding> embedSegments(List<TextSegment> segments) {
        if (liveOpenAiEnabled && embeddingModel.isPresent()) {
            try {
                return embeddingModel.get().embedAll(segments).content();
            } catch (Exception ex) {
                log.warn("OpenAI embedding failed, using deterministic local embedding fallback: {}", ex.getMessage());
            }
        }
        return segments.stream()
                .map(seg -> deterministicEmbedding(seg.text()))
                .toList();
    }

    private Embedding embedQuery(String query) {
        if (liveOpenAiEnabled && embeddingModel.isPresent()) {
            try {
                return embeddingModel.get().embed(query).content();
            } catch (Exception ex) {
                log.warn("OpenAI query embedding failed, using deterministic local embedding fallback: {}", ex.getMessage());
            }
        }
        return deterministicEmbedding(query);
    }

    /**
     * Deterministic L2-normalized bag-of-trigrams embedding for offline tests/demo without API keys.
     */
    private Embedding deterministicEmbedding(String text) {
        float[] vec = new float[FALLBACK_DIMENSION];
        String norm = (text == null ? "" : text).toLowerCase(Locale.ROOT).trim();
        String[] tokens = norm.split("\\s+");
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            int idx = Math.floorMod(token.hashCode(), FALLBACK_DIMENSION);
            vec[idx] += 1.0f;
            for (int i = 0; i + 3 <= token.length(); i++) {
                String tri = token.substring(i, i + 3);
                int triIdx = Math.floorMod(tri.hashCode(), FALLBACK_DIMENSION);
                vec[triIdx] += 0.5f;
            }
        }
        double normSq = 0.0;
        for (float v : vec) {
            normSq += (double) v * v;
        }
        if (normSq > 0.0) {
            float invNorm = (float) (1.0 / Math.sqrt(normSq));
            for (int i = 0; i < vec.length; i++) {
                vec[i] *= invNorm;
            }
        } else {
            vec[0] = 1.0f;
        }
        return Embedding.from(vec);
    }
}
