package com.atguigu.hllai.controller;

import com.atguigu.hllai.constants.ErrorCode;
import com.atguigu.hllai.exception.BusinessException;
import com.atguigu.hllai.repository.RedisChatMemoryReposity;
import com.atguigu.hllai.service.VisitorSessionResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.time.Duration;

@RestController
@RequestMapping("/ai")
public class GameController {

    private static final Logger log = LoggerFactory.getLogger(GameController.class);

    private final ChatClient gameChatClient;
    private final VisitorSessionResolver visitorSessionResolver;

    public GameController(@Qualifier("gameChatClient") ChatClient gameChatClient,
                          ChatMemory chatMemory,
                          VisitorSessionResolver visitorSessionResolver) {
        this.gameChatClient = gameChatClient;
        this.visitorSessionResolver = visitorSessionResolver;
    }

    @RequestMapping(value="/game",produces = "text/plain;charset=utf-8")
    public Flux<String> stream (String prompt,
                                String chatId,
                                HttpServletRequest request,
                                HttpServletResponse response){
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return gameChatClient.prompt()
                .user(prompt)
                .advisors(a->a.param(ChatMemory.CONVERSATION_ID, RedisChatMemoryReposity.scopedConversationId("game", visitorId, chatId)))
                .stream()
                .content()
                .delayElements(Duration.ofMillis(40))
                .onErrorMap(error -> {
                    log.error("游戏 AI 问答失败。visitorId={}, chatId={}", visitorId, chatId, error);
                    return new BusinessException(ErrorCode.AI_SERVICE_ERROR, error);
                });
    }
}
