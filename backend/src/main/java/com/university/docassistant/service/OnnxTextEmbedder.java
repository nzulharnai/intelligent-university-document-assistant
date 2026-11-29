package com.university.docassistant.service;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.onnx.OnnxEmbeddingModel;
import dev.langchain4j.model.embedding.onnx.PoolingMode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * intfloat/multilingual-e5-small (ONNX, 384 dimensions, ~100 languages including Russian and Kazakh) run inside
 * this process through langchain4j: no external API, no text leaves the server. The files are downloaded by
 * scripts/download-model.* into {@code app.embedding.model-dir}; without them, or with
 * {@code app.embedding.enabled=false}, {@link #isReady()} stays false and Q&A search stays full-text only.
 * <p>
 * {@link #load()} is called once in the background after startup (ChunkEmbeddingIndexer), never on a request
 * thread: loading takes a few seconds. E5 expects "query: " before a question and "passage: " before a fragment.
 */
@Slf4j
@Component
public class OnnxTextEmbedder implements TextEmbedder {

    static final String MODEL_FILE = "model.onnx";
    static final String TOKENIZER_FILE = "tokenizer.json";
    private static final String QUERY_PREFIX = "query: ";
    private static final String PASSAGE_PREFIX = "passage: ";

    private final boolean enabled;
    private final Path modelDir;
    private volatile OnnxEmbeddingModel model;
    private boolean loadAttempted;

    public OnnxTextEmbedder(@Value("${app.embedding.enabled:true}") boolean enabled,
                            @Value("${app.embedding.model-dir:models/multilingual-e5-small}") String modelDir) {
        this.enabled = enabled;
        this.modelDir = Path.of(modelDir);
    }

    /** Loads the model once; later calls return the first outcome. Never throws. */
    @Override
    public synchronized boolean load() {
        if (loadAttempted) {
            return model != null;
        }
        loadAttempted = true;
        if (!enabled) {
            log.info("Semantic search is off (app.embedding.enabled=false): Q&A uses full-text search only");
            return false;
        }
        Path modelFile = modelDir.resolve(MODEL_FILE);
        Path tokenizerFile = modelDir.resolve(TOKENIZER_FILE);
        if (!Files.isRegularFile(modelFile) || !Files.isRegularFile(tokenizerFile)) {
            log.warn("Embedding model not found in {}: Q&A uses full-text search only. Install it with "
                    + "scripts/download-model.ps1 (Windows) or scripts/download-model.sh", modelDir.toAbsolutePath());
            return false;
        }
        try {
            long started = System.nanoTime();
            // Runnable::run: one text at a time on the calling thread; ONNX Runtime already uses all cores per text.
            model = new OnnxEmbeddingModel(modelFile, tokenizerFile, PoolingMode.MEAN, Runnable::run);
            log.info("Embedding model loaded from {} in {} ms", modelDir.toAbsolutePath(),
                    (System.nanoTime() - started) / 1_000_000);
            return true;
        } catch (Throwable e) {
            // Also UnsatisfiedLinkError (ONNX Runtime's native library) and OutOfMemoryError: search goes on without it.
            log.warn("Embedding model in {} could not be loaded, Q&A uses full-text search only: {}",
                    modelDir.toAbsolutePath(), e.toString());
            return false;
        }
    }

    @Override
    public boolean isReady() {
        return model != null;
    }

    @Override
    public Optional<float[]> embedQuery(String text) {
        OnnxEmbeddingModel current = model;
        if (current == null || text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(normalized(current.embed(QUERY_PREFIX + text.strip()).content().vector()));
        } catch (RuntimeException e) {
            log.warn("Could not embed a question, falling back to full-text search: {}", e.toString());
            return Optional.empty();
        }
    }

    @Override
    public List<float[]> embedPassages(List<String> texts) {
        OnnxEmbeddingModel current = model;
        if (current == null) {
            throw new IllegalStateException("Embedding model is not loaded");
        }
        List<TextSegment> segments = texts.stream().map(text -> TextSegment.from(PASSAGE_PREFIX + text)).toList();
        return current.embedAll(segments).content().stream().map(Embedding::vector)
                .map(OnnxTextEmbedder::normalized).toList();
    }

    /** Unit length, so a dot product is the cosine similarity. */
    static float[] normalized(float[] vector) {
        double sum = 0;
        for (float value : vector) {
            sum += value * value;
        }
        if (sum == 0) {
            return vector;
        }
        float norm = (float) Math.sqrt(sum);
        float[] result = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            result[i] = vector[i] / norm;
        }
        return result;
    }
}
