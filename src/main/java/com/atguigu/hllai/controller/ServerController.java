package com.atguigu.hllai.controller;

import com.atguigu.hllai.entity.Course;
import com.atguigu.hllai.entity.School;
import com.atguigu.hllai.entity.query.CourseQuery;
import com.atguigu.hllai.entity.query.SchoolQuery;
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

import java.util.List;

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
        String userPrompt = enrichPrompt(prompt != null ? prompt : "");
        return Flux.defer(() -> serverClient.prompt()
                        .user(userPrompt)
                        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID,
                                RedisChatMemoryReposity.scopedConversationId("service", visitorId, chatId)))
                        .stream()
                        .content())
                .onErrorResume(error -> {
                    log.error("AI service failed. visitorId={}, chatId={}", visitorId, chatId, error);
                    return Flux.just("\u8bfe\u7a0b\u670d\u52a1\u6682\u65f6\u4e0d\u53ef\u7528\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5\u3002");
                });
    }

    private String enrichPrompt(String prompt) {
        StringBuilder enriched = new StringBuilder(prompt);
        if (isCourseQuestion(prompt)) {
            appendCourses(enriched, safeQueryCourses());
        }
        if (isSchoolQuestion(prompt)) {
            appendSchools(enriched, safeQuerySchools());
        }
        return enriched.toString();
    }

    private boolean isCourseQuestion(String prompt) {
        return containsAny(prompt, "\u8bfe\u7a0b", "\u7f16\u7a0b", "\u5b66", "\u73ed");
    }

    private boolean isSchoolQuestion(String prompt) {
        return containsAny(prompt, "\u6821\u533a", "\u57ce\u5e02", "\u9644\u8fd1", "\u4e0a\u6d77", "\u5317\u4eac", "\u5e7f\u5dde", "\u6df1\u5733");
    }

    private boolean containsAny(String prompt, String... needles) {
        String text = prompt == null ? "" : prompt;
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private List<Course> safeQueryCourses() {
        try {
            List<Course> courses = courseTools.queryCourse(new CourseQuery());
            return courses == null ? List.of() : courses;
        } catch (RuntimeException ex) {
            log.warn("Course lookup failed while enriching prompt", ex);
            return List.of();
        }
    }

    private List<School> safeQuerySchools() {
        try {
            List<School> schools = courseTools.querySchool(new SchoolQuery());
            return schools == null ? List.of() : schools;
        } catch (RuntimeException ex) {
            log.warn("School lookup failed while enriching prompt", ex);
            return List.of();
        }
    }

    private void appendCourses(StringBuilder prompt, List<Course> courses) {
        if (courses.isEmpty()) {
            return;
        }
        prompt.append("\n\nCourse query results:");
        for (Course course : courses) {
            prompt.append("\n- ").append(course.getCourseName());
            if (course.getCourseType() != null) {
                prompt.append(", type=").append(course.getCourseType());
            }
            if (course.getEdu() != null) {
                prompt.append(", edu=").append(course.getEdu());
            }
            if (course.getPrice() != null) {
                prompt.append(", price=").append(course.getPrice());
            }
        }
    }

    private void appendSchools(StringBuilder prompt, List<School> schools) {
        if (schools.isEmpty()) {
            return;
        }
        prompt.append("\n\nSchool query results:");
        for (School school : schools) {
            prompt.append("\n- ").append(school.getSchoolName());
            if (school.getCity() != null) {
                prompt.append(", city=").append(school.getCity());
            }
        }
    }
}
