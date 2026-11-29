package com.university.docassistant.service;

import com.university.docassistant.config.AsyncConfig;
import com.university.docassistant.util.PgArrays;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Fills document_chunks.embedding in the background, on its own single thread (AsyncConfig.EMBEDDING_EXECUTOR):
 * <ul>
 *   <li>after startup, for every chunk without a vector (documents uploaded before semantic search, or while the
 *   model was missing): the backfill; the application is already serving requests meanwhile;</li>
 *   <li>after a document's chunks are written (ChunksIndexedEvent, after commit): upload, OCR, re-masking.</li>
 * </ul>
 * Chunks are read in batches by id; the vector comes from the chunk's content, which is cut from masked_text, so no
 * personal data is embedded either. Progress goes to the log, and at the end how many chunks have embeddings.
 * Without the model (OnnxTextEmbedder.load() false) nothing runs and Q&A stays full-text only.
 */
@Slf4j
@Component
public class ChunkEmbeddingIndexer {

    private static final long PROGRESS_LOG_INTERVAL_NANOS = 10_000_000_000L;
    /** Batches failing in a row before the run gives up (a broken model); the next trigger tries again. */
    private static final int MAX_FAILED_BATCHES_IN_A_ROW = 3;

    private final JdbcTemplate jdbc;
    private final OnnxTextEmbedder embedder;
    private final TaskExecutor executor;
    private final int batchSize;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean requested = new AtomicBoolean();
    private final AtomicBoolean firstRun = new AtomicBoolean(true);

    public ChunkEmbeddingIndexer(JdbcTemplate jdbc, OnnxTextEmbedder embedder,
                                 @Qualifier(AsyncConfig.EMBEDDING_EXECUTOR) TaskExecutor executor,
                                 @Value("${app.embedding.batch-size:32}") int batchSize) {
        this.jdbc = jdbc;
        this.embedder = embedder;
        this.executor = executor;
        this.batchSize = Math.max(1, batchSize);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        requestRun();
    }

    /** fallbackExecution: also when published outside a transaction. */
    @TransactionalEventListener(fallbackExecution = true)
    public void onChunksIndexed(ChunksIndexedEvent event) {
        requestRun();
    }

    /**
     * Starts a run unless one is going; a request during a run makes it look again at the end, so chunks written
     * meanwhile are not left behind. Never blocks the caller.
     */
    public void requestRun() {
        requested.set(true);
        if (running.compareAndSet(false, true)) {
            try {
                executor.execute(this::drain);
            } catch (RuntimeException e) {
                running.set(false);
                log.warn("Could not start computing chunk embeddings: {}", e.toString());
            }
        }
    }

    private void drain() {
        try {
            while (requested.getAndSet(false)) {
                if (!embedder.load()) {
                    return;
                }
                embedMissing();
            }
        } catch (RuntimeException e) {
            log.warn("Computing chunk embeddings stopped: {}", e.toString());
        } finally {
            running.set(false);
        }
        // A request that came after the loop's last check but before running was cleared.
        if (requested.get()) {
            requestRun();
        }
    }

    /** One pass over the chunks without a vector; returns how many got one. */
    int embedMissing() {
        long missing = count("SELECT COUNT(*) FROM document_chunks WHERE embedding IS NULL");
        if (missing == 0) {
            if (firstRun.getAndSet(false)) {
                long total = count("SELECT COUNT(*) FROM document_chunks");
                log.info("Semantic search: all {} chunk(s) have embeddings", total);
            }
            return 0;
        }
        firstRun.set(false);
        log.info("Semantic search: computing embeddings for {} chunk(s)", missing);
        long started = System.nanoTime();
        long lastLog = started;
        long lastId = 0;
        int done = 0;
        int failed = 0;
        int failedInARow = 0;
        while (!Thread.currentThread().isInterrupted()) {
            List<ChunkText> batch = jdbc.query("""
                            SELECT id, content FROM document_chunks
                            WHERE embedding IS NULL AND id > ? ORDER BY id LIMIT ?
                            """, (row, i) -> new ChunkText(row.getLong("id"), row.getString("content")),
                    lastId, batchSize);
            if (batch.isEmpty()) {
                break;
            }
            lastId = batch.get(batch.size() - 1).id();
            try {
                List<float[]> vectors = embedder.embedPassages(batch.stream().map(ChunkText::content).toList());
                // "AND embedding IS NULL": a chunk re-embedded meanwhile keeps its vector; a deleted one is skipped.
                List<Object[]> rows = new ArrayList<>(batch.size());
                for (int i = 0; i < batch.size(); i++) {
                    rows.add(new Object[]{PgArrays.toRealArray(vectors.get(i)), batch.get(i).id()});
                }
                jdbc.batchUpdate("UPDATE document_chunks SET embedding = CAST(? AS real[]) "
                        + "WHERE id = ? AND embedding IS NULL", rows);
                done += batch.size();
                failedInARow = 0;
            } catch (RuntimeException e) {
                failed += batch.size();
                log.warn("Semantic search: {} chunk(s) up to id {} could not be embedded: {}", batch.size(), lastId,
                        e.toString());
                if (++failedInARow >= MAX_FAILED_BATCHES_IN_A_ROW) {
                    log.warn("Semantic search: stopping after {} failed batches in a row", failedInARow);
                    break;
                }
            }
            long now = System.nanoTime();
            if (now - lastLog >= PROGRESS_LOG_INTERVAL_NANOS) {
                log.info("Semantic search: {} of {} chunk(s) embedded", done, missing);
                lastLog = now;
            }
        }
        long total = count("SELECT COUNT(*) FROM document_chunks");
        long embedded = count("SELECT COUNT(*) FROM document_chunks WHERE embedding IS NOT NULL");
        log.info("Semantic search: {} of {} chunk(s) have embeddings ({} computed now in {} s{})", embedded, total,
                done, (System.nanoTime() - started) / 1_000_000_000L, failed > 0 ? ", " + failed + " failed" : "");
        return done;
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private record ChunkText(long id, String content) {
    }
}
