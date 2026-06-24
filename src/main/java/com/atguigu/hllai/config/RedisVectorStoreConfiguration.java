package com.atguigu.hllai.config;

import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.TokenCountBatchingStrategy;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.observation.VectorStoreObservationConvention;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.ai.vectorstore.redis.autoconfigure.RedisVectorStoreProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.jedis.JedisConnectionFactory;
import org.springframework.beans.factory.annotation.Value;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.JedisPooled;

import java.util.List;

@Configuration
@EnableConfigurationProperties(RedisVectorStoreProperties.class)
public class RedisVectorStoreConfiguration {

    @Bean
    @ConditionalOnMissingBean(VectorStore.class)
    public VectorStore vectorStore(EmbeddingModel embeddingModel,
                                   RedisVectorStoreProperties properties,
                                   JedisConnectionFactory jedisConnectionFactory,
                                   ObjectProvider<ObservationRegistry> observationRegistry,
                                   ObjectProvider<VectorStoreObservationConvention> observationConvention,
                                   ObjectProvider<BatchingStrategy> batchingStrategy,
                                   @Value("${spring.ai.openai.embedding.options.dimensions:1024}") int embeddingDimensions) {
        return RedisVectorStore.builder(
                        jedisPooled(jedisConnectionFactory),
                        new FixedDimensionEmbeddingModel(embeddingModel, embeddingDimensions)
                )
                .initializeSchema(properties.isInitializeSchema())
                .indexName(properties.getIndexName())
                .prefix(properties.getPrefix())
                .metadataFields(knowledgeMetadataFields())
                .observationRegistry(observationRegistry.getIfUnique(() -> ObservationRegistry.NOOP))
                .customObservationConvention(observationConvention.getIfAvailable())
                .batchingStrategy(batchingStrategy.getIfAvailable(TokenCountBatchingStrategy::new))
                .hnswM(properties.getHnsw().getM())
                .hnswEfConstruction(properties.getHnsw().getEfConstruction())
                .hnswEfRuntime(properties.getHnsw().getEfRuntime())
                .build();
    }

    static List<RedisVectorStore.MetadataField> knowledgeMetadataFields() {
        return List.of(
                RedisVectorStore.MetadataField.tag("chatId"),
                RedisVectorStore.MetadataField.tag("fileId"),
                RedisVectorStore.MetadataField.tag("fileName")
        );
    }

    private JedisPooled jedisPooled(JedisConnectionFactory jedisConnectionFactory) {
        DefaultJedisClientConfig.Builder clientConfig = DefaultJedisClientConfig.builder()
                .ssl(jedisConnectionFactory.isUseSsl())
                .timeoutMillis(jedisConnectionFactory.getTimeout())
                .database(jedisConnectionFactory.getDatabase());
        if (jedisConnectionFactory.getPassword() != null && !jedisConnectionFactory.getPassword().isBlank()) {
            clientConfig.password(jedisConnectionFactory.getPassword());
        }
        if (jedisConnectionFactory.getClientName() != null && !jedisConnectionFactory.getClientName().isBlank()) {
            clientConfig.clientName(jedisConnectionFactory.getClientName());
        }
        return new JedisPooled(
                new HostAndPort(jedisConnectionFactory.getHostName(), jedisConnectionFactory.getPort()),
                clientConfig.build()
        );
    }
}
