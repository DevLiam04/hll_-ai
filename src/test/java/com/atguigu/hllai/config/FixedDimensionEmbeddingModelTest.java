package com.atguigu.hllai.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixedDimensionEmbeddingModelTest {

    @Test
    void dimensionsReturnsConfiguredValueWithoutCallingDelegate() {
        AtomicBoolean delegateCalled = new AtomicBoolean(false);
        EmbeddingModel delegate = new EmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                delegateCalled.set(true);
                return new EmbeddingResponse(List.of(new Embedding(new float[]{1.0F}, 0)));
            }

            @Override
            public float[] embed(Document document) {
                delegateCalled.set(true);
                return new float[]{1.0F};
            }
        };

        FixedDimensionEmbeddingModel model = new FixedDimensionEmbeddingModel(delegate, 1024);

        assertEquals(1024, model.dimensions());
        assertFalse(delegateCalled.get());
    }

    @Test
    void embeddingCallsStillDelegateToRealModel() {
        EmbeddingModel delegate = new EmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                return new EmbeddingResponse(List.of(new Embedding(new float[]{1.0F, 0.0F}, 0)));
            }

            @Override
            public float[] embed(Document document) {
                return new float[]{0.0F, 1.0F};
            }
        };

        FixedDimensionEmbeddingModel model = new FixedDimensionEmbeddingModel(delegate, 1024);

        assertArrayEquals(new float[]{0.0F, 1.0F}, model.embed(new Document("content")));
        assertTrue(model.call(new EmbeddingRequest(List.of("content"), null)).getResults().size() == 1);
    }
}
