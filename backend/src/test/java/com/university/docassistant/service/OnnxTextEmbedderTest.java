package com.university.docassistant.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Without the model files (or with app.embedding.enabled=false) the embedder is simply not ready: no exception. */
class OnnxTextEmbedderTest {

    @Test
    void aMissingModelLeavesTheEmbedderNotReady() {
        OnnxTextEmbedder missing = new OnnxTextEmbedder(true, "no/such/dir");
        assertThat(missing.load()).isFalse();
        assertThat(missing.load()).as("tried once").isFalse();
        assertThat(missing.isReady()).isFalse();
        assertThat(missing.embedQuery("вопрос")).isEmpty();
    }

    @Test
    void aDisabledEmbedderNeverLoads() {
        OnnxTextEmbedder off = new OnnxTextEmbedder(false, OnnxTextEmbedderModelTest.MODEL_DIR.toString());
        assertThat(off.load()).isFalse();
        assertThat(off.isReady()).isFalse();
    }

    @Test
    void vectorsAreNormalizedToUnitLength() {
        float[] unit = OnnxTextEmbedder.normalized(new float[]{3, 4});
        assertThat(unit).containsExactly(0.6f, 0.8f);
        assertThat(OnnxTextEmbedder.normalized(new float[]{0, 0})).containsExactly(0f, 0f);
    }
}
