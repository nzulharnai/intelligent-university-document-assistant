package com.university.docassistant.service;

/** A document's chunks were rewritten (DocumentChunkService.index); their embeddings are still to be computed. */
public record ChunksIndexedEvent(Long documentId) {
}
