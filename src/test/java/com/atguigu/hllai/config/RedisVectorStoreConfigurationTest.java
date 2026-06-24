package com.atguigu.hllai.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RedisVectorStoreConfigurationTest {

    @Test
    void commonConfigurationNoLongerDefinesCustomVectorStoreBean() {
        assertThrows(NoSuchMethodException.class, () ->
                CommonConfiguration.class.getMethod("vectorStore")
        );
    }

    @Test
    void knowledgeMetadataFieldsAreIndexedAsTagsForRedisFilters() {
        List<RedisVectorStore.MetadataField> fields = RedisVectorStoreConfiguration.knowledgeMetadataFields();

        assertEquals(List.of("chatId", "fileId", "fileName"), fields.stream()
                .map(RedisVectorStore.MetadataField::name)
                .toList());
        assertEquals(List.of("TAG", "TAG", "TAG"), fields.stream()
                .map(field -> field.fieldType().name())
                .toList());
    }
}
