package com.atguigu.hllai.service;

import io.micrometer.core.annotation.Timed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class KnowledgeVectorSearchService {
    private static final Logger log = LoggerFactory.getLogger(KnowledgeVectorSearchService.class);
    private static final long SLOW_VECTOR_SEARCH_THRESHOLD_MS = 1000L;

    private final VectorStore vectorStore;

    public KnowledgeVectorSearchService(@Lazy VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Timed(value = "hll.ai.knowledge.vector.search", description = "Knowledge base vector search latency")
    public List<Document> search(String scopedChatId, SearchRequest request) {
        long startNanos = System.nanoTime();
        try {
            List<Document> documents = vectorStore.similaritySearch(request);
            logSlowVectorSearch(scopedChatId, request, documents.size(), startNanos);
            return documents;
        } catch (RuntimeException ex) {
            logSlowVectorSearch(scopedChatId, request, -1, startNanos);
            throw ex;
        }
    }

    private void logSlowVectorSearch(String scopedChatId, SearchRequest request, int resultCount, long startNanos) {
        long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L;
        if (elapsedMillis > SLOW_VECTOR_SEARCH_THRESHOLD_MS) {
            log.warn("Slow knowledge vector search: chatId={}, topK={}, threshold={}, resultCount={}, elapsedMs={}",
                    scopedChatId,
                    request.getTopK(),
                    request.getSimilarityThreshold(),
                    resultCount,
                    elapsedMillis);
        }
    }
}
