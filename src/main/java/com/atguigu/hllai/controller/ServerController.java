package com.atguigu.hllai.controller;

import com.atguigu.hllai.constants.ErrorCode;
import com.atguigu.hllai.exception.BusinessException;
import com.atguigu.hllai.repository.RedisChatMemoryReposity;
import com.atguigu.hllai.service.VisitorSessionResolver;
import com.atguigu.hllai.tools.CourseTools;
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

/**
 * AI 课程客服控制器 — 完全依赖 AI Function Calling 自动调度 CourseTools
 */
@RestController
@RequestMapping("/ai")
public class ServerController {

    private static final Logger log = LoggerFactory.getLogger(ServerController.class);

    private final ChatClient serverClient;
    private final CourseTools courseTools;
    private final VisitorSessionResolver visitorSessionResolver;

    public ServerController(@Qualifier("serverChatClient") ChatClient serverClient,
                            ChatMemory chatMemory,
                            CourseTools courseTools,
                            VisitorSessionResolver visitorSessionResolver) {
        this.serverClient = serverClient;
        this.courseTools = courseTools;
        this.visitorSessionResolver = visitorSessionResolver;
    }

    @RequestMapping(value = "/service", produces = "text/plain;charset=utf-8")
    public Flux<String> chat(String prompt,
                             String chatId,
                             HttpServletRequest request,
                             HttpServletResponse response) {
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return Flux.defer(() -> serverClient.prompt()
                        .user(prompt != null ? prompt : "")
                        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID,
                                RedisChatMemoryReposity.scopedConversationId("service", visitorId, chatId)))
                        .stream()
                        .content())
                .onErrorMap(error -> {
                    log.error("客服 AI 问答失败。visitorId={}, chatId={}", visitorId, chatId, error);
                    return new BusinessException(ErrorCode.AI_SERVICE_ERROR, error);
                });
    }
}
