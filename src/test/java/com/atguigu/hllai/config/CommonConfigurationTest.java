package com.atguigu.hllai.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.openai.OpenAiChatModel;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommonConfigurationTest {

    @Test
    void normalChatClientUsesOpenAiCompatibleModel() {
        assertDoesNotThrow(() ->
                CommonConfiguration.class.getMethod("chatClient", OpenAiChatModel.class, ChatMemory.class)
        );
    }

    @Test
    void normalChatClientDoesNotUseRealtimeOnlyModel() {
        assertEquals("qwen-vl-plus", CommonConfiguration.AI_CHAT_MODEL);
        assertFalse(CommonConfiguration.AI_CHAT_MODEL.contains("realtime"));
    }

    @Test
    void normalChatSystemPromptDefinesHllIdentity() {
        String prompt = CommonConfiguration.NORMAL_CHAT_SYSTEM_PROMPT;

        assertAll(
                () -> assertTrue(prompt.contains("hll")),
                () -> assertTrue(prompt.contains("HLL AI Hub")),
                () -> assertTrue(prompt.contains("不要自称")),
                () -> assertTrue(prompt.contains("Qwen")),
                () -> assertTrue(prompt.contains("通义千问")),
                () -> assertTrue(prompt.contains("ChatGPT"))
        );
    }
}
