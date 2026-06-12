package com.atguigu.hllai.DTO;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

public record RedisChatMessage(String role, String content) {
//    这个方法是把springAI的Message转换成你自己的RedisChatMessage,把复杂的Message对象转换成简单的role+content，方便转JSON存Redis
    public static RedisChatMessage from(Message message) {
        return new RedisChatMessage(
                message.getMessageType().name(),
                message.getText()
        );
    }
//这个方法相反，是从Redis中把数据读出来的简单对象,还原成SpringAI能识别的Message
    public Message toMessage() {
        return switch (role) {
            case "USER" -> new UserMessage(content);
            case "ASSISTANT" -> new AssistantMessage(content);
            case "SYSTEM" -> new SystemMessage(content);
            default -> new AssistantMessage(content);
        };
    }
}
