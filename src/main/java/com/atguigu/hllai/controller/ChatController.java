package com.atguigu.hllai.controller;

import com.atguigu.hllai.DTO.RedisChatMessage;
import com.atguigu.hllai.repository.RedisChatMemoryReposity;
import com.atguigu.hllai.service.VisitorSessionResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/ai")
public class ChatController {
    private final ChatClient chatClient;
    private final RedisChatMemoryReposity redisChatMemoryReposity;
    private final VisitorSessionResolver visitorSessionResolver;
    private static final String DEFAULT_MEDIA_PROMPT = "\u8bf7\u6839\u636e\u6211\u4e0a\u4f20\u7684\u6587\u4ef6\u8fdb\u884c\u5206\u6790\u3002";

    public ChatController(@Qualifier("chatClient") ChatClient chatClient,
                          RedisChatMemoryReposity redisChatMemoryReposity,
                          VisitorSessionResolver visitorSessionResolver) {
        this.chatClient = chatClient;
        this.redisChatMemoryReposity = redisChatMemoryReposity;
        this.visitorSessionResolver = visitorSessionResolver;
    }

    @RequestMapping(value = "/chat", produces = "text/plain;charset=utf-8")
    public Flux<String> stream(@RequestParam(required = false, defaultValue = "") String prompt,
                                @RequestParam String chatId,
                                HttpServletRequest request,
                                HttpServletResponse response,
                                @RequestParam(value = "files", required = false) MultipartFile[] files) {
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        String conversationId = RedisChatMemoryReposity.scopedConversationId("chat", visitorId, chatId);
        MultipartFile[] mediaFiles = files == null ? new MultipartFile[0] : files;
        if (Arrays.stream(mediaFiles).noneMatch(file -> file != null && !file.isEmpty())) {
            return chatClient.prompt()
                    .user(prompt)
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                    .stream()
                    .content()
                    .delayElements(Duration.ofMillis(30));
        }
        String userPrompt = prompt.isBlank() ? DEFAULT_MEDIA_PROMPT : prompt;
        return chatClient.prompt()
                .user(user -> {
                    user.text(userPrompt);
                    Arrays.stream(mediaFiles)
                            .filter(file -> file != null && !file.isEmpty())
                            .forEach(file -> {
                                String contentType = file.getContentType() == null
                                        ? MediaType.APPLICATION_OCTET_STREAM_VALUE
                                        : file.getContentType();
                                user.media(MimeTypeUtils.parseMimeType(contentType), file.getResource());
                            });
                })
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .stream()
                .content()
                .delayElements(Duration.ofMillis(30));
    }
    @GetMapping("/history/{type}")
    private List<String> history(@PathVariable String type,
                                 HttpServletRequest request,
                                 HttpServletResponse response){
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return redisChatMemoryReposity.findConversationIds(type, visitorId);
    }
    @GetMapping("/history/{type}/{chatId}")
    private  List<RedisChatMessage> historyMessage(@PathVariable String type,
                                                   @PathVariable String chatId,
                                                   HttpServletRequest request,
                                                   HttpServletResponse response){
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        List<Message> message = redisChatMemoryReposity.findByConversationId(type, visitorId, chatId);
        return message.stream()
                .map(RedisChatMessage::from)
                .toList();
    }
}
