package com.atguigu.hllai.service;

import com.atguigu.hllai.repository.FileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

class KnowledgeServiceWiringTest {

    @Test
    void knowledgeServiceUsesDedicatedKnowledgeChatClient() {
        ChatClient normalChatClient = mock(ChatClient.class);
        ChatClient knowledgeChatClient = mock(ChatClient.class);

        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(FileRepository.class, () -> mock(FileRepository.class));
            context.registerBean(VectorStore.class, () -> mock(VectorStore.class));
            context.registerBean(KnowledgeVectorSearchService.class);
            context.registerBean("chatClient", ChatClient.class, () -> normalChatClient);
            context.registerBean("knowledgeChatClient", ChatClient.class, () -> knowledgeChatClient);
            context.registerBean(KnowledgeService.class);
            context.refresh();

            KnowledgeService service = context.getBean(KnowledgeService.class);

            assertSame(knowledgeChatClient, ReflectionTestUtils.getField(service, "chatClient"));
        }
    }
}
