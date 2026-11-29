package com.university.docassistant.service;

import java.util.List;
import java.util.Optional;

/**
 * Turns text into a vector for semantic search: texts that mean the same thing get close vectors, even without a
 * shared word. Vectors are unit length, so their dot product is their cosine similarity. A question and a fragment
 * are embedded differently (see OnnxTextEmbedder), so the two methods are not interchangeable.
 */
public interface TextEmbedder {

    /** Prepares the model if needed (slow: call it in the background) and returns {@link #isReady()}. Never throws. */
    default boolean load() {
        return isReady();
    }

    /** The model is loaded and can embed; false means search is full-text only. */
    boolean isReady();

    /** The question's vector; empty when the model is not ready or fails. Never throws. */
    Optional<float[]> embedQuery(String text);

    /** One vector per fragment, in order. Throws when the model is not ready or fails. */
    List<float[]> embedPassages(List<String> texts);
}
