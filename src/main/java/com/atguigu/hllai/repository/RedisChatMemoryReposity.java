package com.atguigu.hllai.repository;

import com.atguigu.hllai.DTO.RedisChatMessage;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.Message;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Repository
public class RedisChatMemoryReposity implements ChatMemoryRepository {
    private static final String CONVERSION_IDS_KEY = "hll-ai:chat-memory:conversation-ids";
    private static final String MESSAGE_KEYPREFIX = "hll-ai:chat-memory:conversations:";
    private static final String MESSAGE_KEYSUFFIX = ":messages";

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    public RedisChatMemoryReposity(StringRedisTemplate stringRedisTemplate, ObjectMapper objectMapper) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<String> findConversationIds() {
        Set<String> ids = stringRedisTemplate.opsForZSet().reverseRange(CONVERSION_IDS_KEY, 0, -1);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(ids);
    }

    public List<String> findConversationIds(String type) {
        String prefix = conversationPrefix(type);
        return findConversationIds().stream()
                .filter(id -> id.startsWith(prefix))
                .map(id -> id.substring(prefix.length()))
                .toList();
    }

    public List<String> findConversationIds(String type, String visitorId) {
        String prefix = scopedConversationPrefix(type, visitorId);
        return findConversationIds().stream()
                .filter(id -> id.startsWith(prefix))
                .map(id -> id.substring(prefix.length()))
                .toList();
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        String key = MESSAGE_KEYPREFIX + conversationId + MESSAGE_KEYSUFFIX;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (json == null || json.isEmpty()) {
            return List.of();
        }
        List<RedisChatMessage> redisChatMessages = objectMapper.readValue(
                json,
                new TypeReference<List<RedisChatMessage>>() {}
        );
        List<Message> messages = new ArrayList<>();
        for (RedisChatMessage chatMessage : redisChatMessages) {
            messages.add(chatMessage.toMessage());
        }
        return messages;
    }

    public List<Message> findByConversationId(String type, String conversationId) {
        return findByConversationId(scopedConversationId(type, conversationId));
    }

    public List<Message> findByConversationId(String type, String visitorId, String conversationId) {
        return findByConversationId(scopedConversationId(type, visitorId, conversationId));
    }

    public static String scopedConversationId(String type, String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            throw new IllegalArgumentException("conversationId must not be blank");
        }
        String prefix = conversationPrefix(type);
        if (conversationId.startsWith(prefix)) {
            return conversationId;
        }
        return prefix + conversationId;
    }

    public static String scopedConversationId(String type, String visitorId, String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            throw new IllegalArgumentException("conversationId must not be blank");
        }
        String prefix = scopedConversationPrefix(type, visitorId);
        if (conversationId.startsWith(prefix)) {
            return conversationId;
        }
        return prefix + conversationId;
    }

    private static String conversationPrefix(String type) {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("type must not be blank");
        }
        return type.trim().toLowerCase() + ":";
    }

    private static String scopedConversationPrefix(String type, String visitorId) {
        if (visitorId == null || visitorId.isBlank()) {
            throw new IllegalArgumentException("visitorId must not be blank");
        }
        return visitorId.trim() + ":" + conversationPrefix(type);
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        List<RedisChatMessage> redisChatMessages = new ArrayList<>();
        for (Message message : messages) {
            redisChatMessages.add(RedisChatMessage.from(message));
        }
        String key = MESSAGE_KEYPREFIX + conversationId + MESSAGE_KEYSUFFIX;
        String json = objectMapper.writeValueAsString(redisChatMessages);
        stringRedisTemplate.opsForValue().set(key, json);
        stringRedisTemplate.opsForZSet().add(CONVERSION_IDS_KEY, conversationId, System.currentTimeMillis());
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        stringRedisTemplate.delete(MESSAGE_KEYPREFIX + conversationId + MESSAGE_KEYSUFFIX);
        stringRedisTemplate.opsForZSet().remove(CONVERSION_IDS_KEY, conversationId);
    }
}
