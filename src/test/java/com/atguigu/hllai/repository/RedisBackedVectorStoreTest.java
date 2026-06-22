package com.atguigu.hllai.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedisBackedVectorStoreTest {
    private final Map<String, String> values = new HashMap<>();
    private final Set<String> ids = new java.util.LinkedHashSet<>();

    private RedisBackedVectorStore vectorStore;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        SetOperations<String, String> setOperations = mock(SetOperations.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(valueOperations.get(anyString())).thenAnswer(invocation -> values.get(invocation.getArgument(0)));
        when(setOperations.members(anyString())).thenReturn(ids);
        when(setOperations.add(anyString(), anyString())).thenAnswer(invocation -> {
            ids.add(invocation.getArgument(1));
            return 1L;
        });
        when(valueOperations.setIfAbsent(anyString(), anyString())).thenReturn(true);
        org.mockito.Mockito.doAnswer(invocation -> {
            values.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(valueOperations).set(anyString(), anyString());

        vectorStore = new RedisBackedVectorStore(redisTemplate, new ObjectMapper(), new TestEmbeddingModel());
    }

    @Test
    void searchesDocumentsByChatIdAndScore() {
        vectorStore.add(List.of(
                new Document("Java Redis vector", Map.of("chatId", "chat-1")),
                new Document("unrelated content", Map.of("chatId", "chat-1")),
                new Document("Java Redis vector", Map.of("chatId", "chat-2"))
        ));

        List<Document> documents = vectorStore.similaritySearch(SearchRequest.builder()
                .query("Java Redis")
                .topK(5)
                .similarityThreshold(0.0)
                .filterExpression("chatId == 'chat-1'")
                .build());

        assertEquals(2, documents.size());
        assertTrue(documents.stream().allMatch(document -> "chat-1".equals(document.getMetadata().get("chatId"))));
        assertEquals("Java Redis vector", documents.get(0).getText());
    }

    private static class TestEmbeddingModel implements EmbeddingModel {
        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = request.getInstructions().stream()
                    .map(text -> new Embedding(embedText(text), 0))
                    .toList();
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return embedText(document.getText());
        }

        private float[] embedText(String text) {
            if (text != null && text.contains("Java Redis")) {
                return new float[]{1.0F, 0.0F};
            }
            return new float[]{0.0F, 1.0F};
        }
    }
}
