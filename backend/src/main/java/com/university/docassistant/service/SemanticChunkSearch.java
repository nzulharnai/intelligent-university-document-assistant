package com.university.docassistant.service;

import com.university.docassistant.repository.DocumentChunkRepository;
import com.university.docassistant.repository.DocumentChunkRepository.ChunkHit;
import com.university.docassistant.util.PgArrays;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The semantic half of Q&A retrieval: the question's vector against the chunk embeddings, by cosine similarity.
 * Authorization stays where it was: the caller passes the allowed courses (or a document already checked), and the
 * queries filter by them before ranking. Every failure - no model, a question that cannot be embedded, a database
 * error - gives an empty list, never an exception: the user then gets the full-text answer as before.
 */
@Slf4j
@Service
public class SemanticChunkSearch {

    private final TextEmbedder embedder;
    private final DocumentChunkRepository chunks;
    private final double minSimilarity;

    public SemanticChunkSearch(TextEmbedder embedder, DocumentChunkRepository chunks,
                               @Value("${app.embedding.min-similarity:0.0}") double minSimilarity) {
        this.embedder = embedder;
        this.chunks = chunks;
        this.minSimilarity = minSimilarity;
    }

    /** The best {@code limit} chunks by meaning among the documents of {@code courseIds} (not empty). */
    public List<ChunkHit> inCourses(String question, List<Long> courseIds, boolean includeTeacherOnly, int limit) {
        if (courseIds.isEmpty()) {
            return List.of();
        }
        return search(question, vector -> chunks.semanticInCourses(courseIds, includeTeacherOnly, vector, limit));
    }

    /** The best {@code limit} chunks by meaning in one document the user may view. */
    public List<ChunkHit> inDocument(String question, Long documentId, int limit) {
        return search(question, vector -> chunks.semanticInDocument(documentId, vector, limit));
    }

    private List<ChunkHit> search(String question, Function<String, List<ChunkHit>> query) {
        if (!embedder.isReady()) {
            return List.of();
        }
        Optional<float[]> vector = embedder.embedQuery(question);
        if (vector.isEmpty()) {
            return List.of();
        }
        try {
            return query.apply(PgArrays.toRealArray(vector.get())).stream()
                    .filter(hit -> hit.getScore() != null && hit.getScore() >= minSimilarity)
                    .toList();
        } catch (RuntimeException e) {
            log.warn("Semantic search failed, answering from full-text search only: {}", e.toString());
            return List.of();
        }
    }
}
