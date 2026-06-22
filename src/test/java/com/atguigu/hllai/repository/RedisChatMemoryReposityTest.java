package com.atguigu.hllai.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedisChatMemoryReposityTest {
    private final Map<String, String> values = new HashMap<>();
    private final Set<String> conversationIds = new LinkedHashSet<>();

    private RedisChatMemoryReposity repository;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        ZSetOperations<String, String> zSetOperations = mock(ZSetOperations.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(valueOperations.get(anyString())).thenAnswer(invocation -> values.get(invocation.getArgument(0)));
        when(zSetOperations.reverseRange(anyString(), org.mockito.ArgumentMatchers.eq(0L), org.mockito.ArgumentMatchers.eq(-1L)))
                .thenReturn(conversationIds);
        when(zSetOperations.add(anyString(), anyString(), anyDouble())).thenAnswer(invocation -> {
            conversationIds.add(invocation.getArgument(1));
            return true;
        });
        doAnswer(invocation -> {
            values.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(valueOperations).set(anyString(), anyString());

        repository = new RedisChatMemoryReposity(redisTemplate, new ObjectMapper());
    }

    @Test
    void findConversationIdsReturnsOnlyRequestedTypeWithoutPrefix() {
        repository.saveAll("service:chat-1", List.of(new UserMessage("service")));
        repository.saveAll("chat:chat-2", List.of(new UserMessage("chat")));
        repository.saveAll("pdf:chat-3", List.of(new UserMessage("pdf")));
        repository.saveAll("game:chat-4", List.of(new UserMessage("game")));

        assertEquals(List.of("chat-1"), repository.findConversationIds("service"));
    }

    @Test
    void findByConversationIdReadsOnlyRequestedType() {
        repository.saveAll("service:chat-1", List.of(new UserMessage("service question")));
        repository.saveAll("chat:chat-1", List.of(new AssistantMessage("normal chat answer")));

        List<Message> messages = repository.findByConversationId("service", "chat-1");

        assertEquals(1, messages.size());
        assertEquals("service question", messages.get(0).getText());
    }

    @Test
    void findConversationIdsReturnsOnlyRequestedVisitorAndType() {
        repository.saveAll("visitor-a:chat:chat-1", List.of(new UserMessage("visitor a")));
        repository.saveAll("visitor-b:chat:chat-2", List.of(new UserMessage("visitor b")));
        repository.saveAll("visitor-a:service:chat-3", List.of(new UserMessage("service history")));

        assertEquals(List.of("chat-1"), repository.findConversationIds("chat", "visitor-a"));
        assertEquals(List.of("chat-2"), repository.findConversationIds("chat", "visitor-b"));
    }

    @Test
    void findConversationIdsReturnsOnlyRequestedVisitorAndPdfType() {
        repository.saveAll("visitor-a:pdf:pdf-1", List.of(new UserMessage("visitor a pdf")));
        repository.saveAll("visitor-b:pdf:pdf-2", List.of(new UserMessage("visitor b pdf")));
        repository.saveAll("visitor-a:chat:chat-1", List.of(new UserMessage("visitor a chat")));

        assertEquals(List.of("pdf-1"), repository.findConversationIds("pdf", "visitor-a"));
        assertEquals(List.of("pdf-2"), repository.findConversationIds("pdf", "visitor-b"));
    }

    @Test
    void findByConversationIdReadsOnlyRequestedVisitor() {
        repository.saveAll("visitor-a:chat:chat-1", List.of(new UserMessage("visitor a question")));
        repository.saveAll("visitor-b:chat:chat-1", List.of(new AssistantMessage("visitor b answer")));

        List<Message> messages = repository.findByConversationId("chat", "visitor-a", "chat-1");

        assertEquals(1, messages.size());
        assertEquals("visitor a question", messages.get(0).getText());
    }
}
