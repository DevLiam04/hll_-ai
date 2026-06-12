package com.atguigu.hllai.controller;

import com.atguigu.hllai.repository.RedisChatMemoryReposity;
import com.atguigu.hllai.service.VisitorSessionResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/ai")
public class GameController {
    private final ChatClient gameChatClient;
    private final VisitorSessionResolver visitorSessionResolver;

    public GameController(@Qualifier("gameChatClient") ChatClient gameChatClient,
                          ChatMemory chatMemory,
                          VisitorSessionResolver visitorSessionResolver) {
        this.gameChatClient = gameChatClient;
        this.visitorSessionResolver = visitorSessionResolver;
    }

    @RequestMapping(value="/game",produces = "text/html;charset=utf-8")
    public Flux<String> stream (String prompt,
                                String chatId,
                                HttpServletRequest request,
                                HttpServletResponse response){
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return gameChatClient.prompt()
                .user(prompt)
                .advisors(a->a.param(ChatMemory.CONVERSATION_ID, RedisChatMemoryReposity.scopedConversationId("game", visitorId, chatId)))
                .stream()
                .content();
    }
}
