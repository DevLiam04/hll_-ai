package com.atguigu.hllai.controller;

import com.atguigu.hllai.repository.RedisChatMemoryReposity;
import com.atguigu.hllai.service.VisitorSessionResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.MimeType;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.function.Consumer;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatControllerTest {

    private final ChatClient chatClient = mock(ChatClient.class);
    private final RedisChatMemoryReposity chatMemoryRepository = mock(RedisChatMemoryReposity.class);
    private final VisitorSessionResolver visitorSessionResolver = mock(VisitorSessionResolver.class);
    private final ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
    private final ChatClient.PromptUserSpec promptUserSpec = mock(ChatClient.PromptUserSpec.class);
    private final ChatClient.StreamResponseSpec streamResponseSpec = mock(ChatClient.StreamResponseSpec.class);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ChatController(chatClient, chatMemoryRepository, visitorSessionResolver))
                .build();
    }

    @Test
    void chatStreamsTextAnswer() throws Exception {
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenReturn("visitor-a");
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("hello ", "hll"));

        MvcResult result = mockMvc.perform(post("/ai/chat")
                        .param("prompt", "who are you?")
                        .param("chatId", "chat-1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string("hello hll"));

        verify(requestSpec).stream();
        verify(requestSpec, never()).call();
    }

    @Test
    void chatStreamsAnswerWithUploadedMedia() throws Exception {
        MockMultipartFile image = new MockMultipartFile(
                "files",
                "demo.png",
                "image/png",
                "image-content".getBytes()
        );
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenReturn("visitor-a");
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyUserConsumer())).thenAnswer(invocation -> {
            Consumer<ChatClient.PromptUserSpec> consumer = invocation.getArgument(0);
            consumer.accept(promptUserSpec);
            return requestSpec;
        });
        when(promptUserSpec.text("describe this image")).thenReturn(promptUserSpec);
        when(promptUserSpec.media(any(MimeType.class), any(org.springframework.core.io.Resource.class)))
                .thenReturn(promptUserSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("image ", "answer"));

        MvcResult result = mockMvc.perform(multipart("/ai/chat")
                        .file(image)
                        .param("prompt", "describe this image")
                        .param("chatId", "chat-1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string("image answer"));

        verify(promptUserSpec).text("describe this image");
        verify(promptUserSpec).media(any(MimeType.class), any(org.springframework.core.io.Resource.class));
        verify(requestSpec).stream();
        verify(requestSpec, never()).call();
    }

    @Test
    void historyReturnsConversationIdsByType() throws Exception {
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenReturn("visitor-a");
        when(chatMemoryRepository.findConversationIds("chat", "visitor-a")).thenReturn(List.of("chat-1", "chat-2"));

        mockMvc.perform(get("/ai/history/chat"))
                .andExpect(status().isOk())
                .andExpect(content().json("[\"chat-1\",\"chat-2\"]"));

        verify(chatMemoryRepository).findConversationIds("chat", "visitor-a");
    }

    @Test
    void historyMessageReturnsConversationMessagesByType() throws Exception {
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenReturn("visitor-a");
        when(chatMemoryRepository.findByConversationId("chat", "visitor-a", "chat-1"))
                .thenReturn(List.of(new UserMessage("hello"), new AssistantMessage("hello, hll")));

        mockMvc.perform(get("/ai/history/chat/chat-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"role\":\"USER\"")))
                .andExpect(content().string(containsString("\"content\":\"hello\"")))
                .andExpect(content().string(containsString("\"role\":\"ASSISTANT\"")));

        verify(chatMemoryRepository).findByConversationId("chat", "visitor-a", "chat-1");
    }

    @Test
    void historySetsVisitorCookieWhenResolverCreatesOne() throws Exception {
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenAnswer(invocation -> {
            jakarta.servlet.http.HttpServletResponse response = invocation.getArgument(1);
            response.addHeader(HttpHeaders.SET_COOKIE, "hll_ai_visitor_id=generated-visitor; Path=/; HttpOnly; SameSite=Lax");
            return "generated-visitor";
        });
        when(chatMemoryRepository.findConversationIds("chat", "generated-visitor")).thenReturn(List.of());

        mockMvc.perform(get("/ai/history/chat"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("hll_ai_visitor_id=generated-visitor")));
    }

    @SuppressWarnings("unchecked")
    private static Consumer<ChatClient.AdvisorSpec> anyConsumer() {
        return any(Consumer.class);
    }

    @SuppressWarnings("unchecked")
    private static Consumer<ChatClient.PromptUserSpec> anyUserConsumer() {
        return any(Consumer.class);
    }
}
