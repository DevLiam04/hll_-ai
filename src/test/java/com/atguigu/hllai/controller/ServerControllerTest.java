package com.atguigu.hllai.controller;

import com.atguigu.hllai.entity.Course;
import com.atguigu.hllai.entity.School;
import com.atguigu.hllai.service.VisitorSessionResolver;
import com.atguigu.hllai.tools.CourseTools;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import reactor.core.publisher.Flux;

import java.util.function.Consumer;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ServerControllerTest {

    private final ChatClient serverClient = mock(ChatClient.class);
    private final ChatMemory chatMemory = mock(ChatMemory.class);
    private final CourseTools courseTools = mock(CourseTools.class);
    private final VisitorSessionResolver visitorSessionResolver = mock(VisitorSessionResolver.class);
    private final ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
    private final ChatClient.StreamResponseSpec streamResponseSpec = mock(ChatClient.StreamResponseSpec.class);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ServerController(serverClient, chatMemory, courseTools, visitorSessionResolver))
                .build();
    }

    @Test
    void serviceAddsCourseQueryResultToPromptWhenUserAsksCourses() throws Exception {
        Course course = new Course()
                .setCourseName("Java全栈开发")
                .setCourseType("编程")
                .setEdu(2)
                .setPrice(12999L)
                .setDuration(180);
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenReturn("visitor-a");
        when(courseTools.queryCourse(any())).thenReturn(java.util.List.of(course));
        when(serverClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("有 Java 全栈开发课程"));

        MvcResult result = mockMvc.perform(get("/ai/service")
                        .param("prompt", "有什么编程课程")
                        .param("chatId", "service-1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string("有 Java 全栈开发课程"));

        verify(requestSpec).user(contains("Java全栈开发"));
    }

    @Test
    void serviceAddsSchoolQueryResultToPromptWhenUserAsksCityCampus() throws Exception {
        School school = new School()
                .setSchoolName("深圳校区")
                .setCity("深圳");
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenReturn("visitor-a");
        when(courseTools.querySchool(any())).thenReturn(java.util.List.of(school));
        when(serverClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("深圳有深圳校区"));

        MvcResult result = mockMvc.perform(get("/ai/service")
                        .param("prompt", "我在深圳")
                        .param("chatId", "service-1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string("深圳有深圳校区"));

        verify(requestSpec).user(contains("深圳校区"));
    }

    @Test
    void serviceReturnsReadableMessageWhenCourseToolOrModelFails() throws Exception {
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenReturn("visitor-a");
        when(serverClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.error(new RuntimeException("database unavailable")));

        MvcResult result = mockMvc.perform(get("/ai/service")
                        .param("prompt", "有什么课程")
                        .param("chatId", "service-1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("课程")))
                .andExpect(content().string(containsString("稍后")));
    }

    @Test
    void serviceReturnsReadableMessageWhenRequestCreationFails() throws Exception {
        when(visitorSessionResolver.resolveVisitorId(any(), any())).thenReturn("visitor-a");
        when(serverClient.prompt()).thenThrow(new RuntimeException("client unavailable"));

        MvcResult result = mockMvc.perform(get("/ai/service")
                        .param("prompt", "有什么课程")
                        .param("chatId", "service-1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("课程")))
                .andExpect(content().string(containsString("稍后")));
    }

    @SuppressWarnings("unchecked")
    private static Consumer<ChatClient.AdvisorSpec> anyConsumer() {
        return any(Consumer.class);
    }
}
