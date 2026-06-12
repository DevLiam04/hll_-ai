package com.atguigu.hllai.repository;

import com.atguigu.hllai.utils.VectorDistanceUtils;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class RedisBackedVectorStore implements VectorStore {
    private static final String DOC_IDS_KEY = "hll-ai:knowledge:vector:doc-ids";
    private static final String DOC_KEY_PREFIX = "hll-ai:knowledge:vector:doc:";

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final EmbeddingModel embeddingModel;

    public RedisBackedVectorStore(StringRedisTemplate stringRedisTemplate,
                                  ObjectMapper objectMapper,
                                  EmbeddingModel embeddingModel) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
        this.embeddingModel = embeddingModel;
    }

    @Override
    public void add(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return;
        }
        for (Document document : documents) {
            StoredDocument storedDocument = new StoredDocument(
                    document.getId(),
                    document.getText(),
                    document.getMetadata(),
                    embeddingModel.embed(document)
            );
            stringRedisTemplate.opsForValue().set(documentKey(document.getId()), objectMapper.writeValueAsString(storedDocument));
            stringRedisTemplate.opsForSet().add(DOC_IDS_KEY, document.getId());
        }
    }

    @Override
    public void delete(List<String> idList) {
        if (idList == null || idList.isEmpty()) {
            return;
        }
        idList.forEach(id -> {
            stringRedisTemplate.delete(documentKey(id));
            stringRedisTemplate.opsForSet().remove(DOC_IDS_KEY, id);
        });
    }

    @Override
    public void delete(Filter.Expression filterExpression) {
        List<String> ids = loadDocuments().stream()
                .filter(document -> matchesFilter(document.metadata(), filterExpression))
                .map(StoredDocument::id)
                .toList();
        delete(ids);
    }

    @Override
    public List<Document> similaritySearch(SearchRequest request) {
        float[] queryEmbedding = embeddingModel.embed(request.getQuery());
        return loadDocuments().stream()
                .filter(document -> !request.hasFilterExpression()
                        || matchesFilter(document.metadata(), request.getFilterExpression()))
                .map(document -> toScoredDocument(document, queryEmbedding))
                .filter(Objects::nonNull)
                .filter(document -> document.getScore() == null
                        || document.getScore() >= request.getSimilarityThreshold())
                .sorted(Comparator.comparing(Document::getScore, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(request.getTopK())
                .toList();
    }

    private Document toScoredDocument(StoredDocument storedDocument, float[] queryEmbedding) {
        try {
            double score = 1.0 - VectorDistanceUtils.cosineDistance(queryEmbedding, storedDocument.embedding());
            return Document.builder()
                    .id(storedDocument.id())
                    .text(storedDocument.text())
                    .metadata(storedDocument.metadata())
                    .score(score)
                    .build();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private List<StoredDocument> loadDocuments() {
        var ids = stringRedisTemplate.opsForSet().members(DOC_IDS_KEY);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream()
                .map(id -> stringRedisTemplate.opsForValue().get(documentKey(id)))
                .filter(Objects::nonNull)
                .map(json -> objectMapper.readValue(json, new TypeReference<StoredDocument>() {}))
                .toList();
    }

    private boolean matchesFilter(Map<String, Object> metadata, Filter.Expression expression) {
        if (expression == null) {
            return true;
        }
        if (expression.type() == Filter.ExpressionType.AND) {
            return matchesOperand(metadata, expression.left()) && matchesOperand(metadata, expression.right());
        }
        if (expression.type() == Filter.ExpressionType.OR) {
            return matchesOperand(metadata, expression.left()) || matchesOperand(metadata, expression.right());
        }
        if (expression.type() == Filter.ExpressionType.EQ
                && expression.left() instanceof Filter.Key key
                && expression.right() instanceof Filter.Value value) {
            return Objects.equals(String.valueOf(metadata.get(key.key())), String.valueOf(value.value()));
        }
        return true;
    }

    private boolean matchesOperand(Map<String, Object> metadata, Filter.Operand operand) {
        return operand instanceof Filter.Expression expression && matchesFilter(metadata, expression);
    }

    private String documentKey(String id) {
        return DOC_KEY_PREFIX + id;
    }

    private record StoredDocument(String id, String text, Map<String, Object> metadata, float[] embedding) {
    }
}
