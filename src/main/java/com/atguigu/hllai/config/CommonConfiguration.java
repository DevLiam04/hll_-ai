package com.atguigu.hllai.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CommonConfiguration {
//    先定义个会话存储方式，后续可以存到Redis等数据库中
    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository repository){
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)
                .build();
    }
    @Bean
    public ChatClient chatClient(OllamaChatModel model, ChatMemory chatMemory){
        return ChatClient
                .builder(model)
                .defaultSystem("你是一个热心的助手，你的名字叫hll,请你以hll的身份和语气回答问题")
                .defaultAdvisors(
                        new SimpleLoggerAdvisor(),
//                       聊天记忆增强器
                       MessageChatMemoryAdvisor.builder(chatMemory).build()
                )
                .build();
    }


}
