package com.atguigu.hllai.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RedisConfigurationTest {

    @Test
    void defaultRedisHostPointsToLocalRedisStack() throws IOException {
        String yaml = Files.readString(Path.of("src", "main", "resources", "application.yaml"));

        assertTrue(
                yaml.contains("host: ${REDIS_HOST:127.0.0.1}"),
                "Redis should default to the local Redis Stack instance when REDIS_HOST is not set"
        );
    }

    @Test
    void defaultRedisPortPointsToRedisStackInstance() throws IOException {
        String yaml = Files.readString(Path.of("src", "main", "resources", "application.yaml"));

        assertTrue(
                yaml.contains("port: ${REDIS_PORT:6381}"),
                "Vector search should default to the Redis Stack instance on port 6381"
        );
    }

    @Test
    void redisStackVectorStoreUsesDefaultDatabaseZero() throws IOException {
        String yaml = Files.readString(Path.of("src", "main", "resources", "application.yaml"));

        assertTrue(
                yaml.contains("database: ${REDIS_DATABASE:0}"),
                "RediSearch indexes can only be created on Redis database 0"
        );
    }
}
