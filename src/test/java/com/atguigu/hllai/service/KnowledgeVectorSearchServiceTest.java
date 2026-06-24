package com.atguigu.hllai.service;

import io.micrometer.core.annotation.Timed;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowledgeVectorSearchServiceTest {

    @Test
    void searchMethodIsTimedForRetrievalLatency() throws Exception {
        Timed timed = KnowledgeVectorSearchService.class
                .getMethod("search", String.class, SearchRequest.class)
                .getAnnotation(Timed.class);

        assertNotNull(timed);
        assertEquals("hll.ai.knowledge.vector.search", timed.value());
    }

    @Test
    void searchDelegatesToVectorStore() {
        VectorStore vectorStore = mock(VectorStore.class);
        SearchRequest request = SearchRequest.builder()
                .query("question")
                .topK(5)
                .similarityThreshold(0.0)
                .build();
        Document document = new Document("PDF context", Map.of("chatId", "chat-1"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(document));
        KnowledgeVectorSearchService service = new KnowledgeVectorSearchService(vectorStore);

        List<Document> result = service.search("chat-1", request);

        assertEquals(List.of(document), result);
        verify(vectorStore).similaritySearch(request);
    }
}
