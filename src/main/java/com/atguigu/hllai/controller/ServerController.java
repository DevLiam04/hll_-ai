package com.atguigu.hllai.controller;

import com.atguigu.hllai.constants.ErrorCode;
import com.atguigu.hllai.exception.BusinessException;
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
    private static final String SERVICE_ERROR_MESSAGE = "课程数据暂时查询失败，请稍后再试，或留下联系方式后由老师帮你确认。";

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
    @RequestMapping(value = "/service",produces = "text/html;charset=utf-8")
    public Flux<String> chat(String prompt,
                             String chatId,
                             HttpServletRequest request,
                             HttpServletResponse response){
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return Flux.defer(() -> serverClient.prompt()
                        .user(buildPromptWithServiceData(prompt))
                        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, RedisChatMemoryReposity.scopedConversationId("service", visitorId, chatId)))
                        .stream()
                        .content())
                .onErrorResume(error -> {
                    log.warn("Customer service chat failed. visitorId={}, chatId={}", visitorId, chatId, error);
                    return Flux.just(SERVICE_ERROR_MESSAGE);
                .onErrorMap(error -> {
                    log.error("客服 AI 问答失败。visitorId={}, chatId={}", visitorId, chatId, error);
                    return new BusinessException(ErrorCode.AI_SERVICE_ERROR, error);
                });
    }

    private String buildPromptWithServiceData(String prompt) {
        StringBuilder builder = new StringBuilder();
        builder.append("用户问题：").append(prompt == null ? "" : prompt).append("\n\n");
        String serviceData = collectServiceData(prompt);
        if (!serviceData.isBlank()) {
            builder.append("【本轮已查询到的业务数据】\n")
                    .append(serviceData)
                    .append("\n请优先依据以上业务数据回答，不要再声称系统故障或无法查询。\n");
        }
        return builder.toString();
    }

    private String collectServiceData(String prompt) {
        if (prompt == null || prompt.isBlank()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        if (looksLikeCourseQuestion(prompt)) {
            appendCourses(builder, prompt);
        }
        if (looksLikeSchoolQuestion(prompt)) {
            appendSchools(builder, prompt);
        }
        return builder.toString();
    }

    private void appendCourses(StringBuilder builder, String prompt) {
        try {
            CourseQuery query = new CourseQuery();
            query.setType(extractCourseType(prompt));
            List<Course> courses = courseTools.queryCourse(query);
            if (courses == null || courses.isEmpty()) {
                builder.append("课程查询结果：暂无匹配课程。\n");
                return;
            }
            builder.append("课程查询结果：\n");
            for (Course course : courses) {
                builder.append("- ")
                        .append(valueOrDash(course.getCourseName()))
                        .append("，类型：").append(valueOrDash(course.getCourseType()))
                        .append("，学历要求：").append(course.getEdu() == null ? "-" : course.getEdu())
                        .append("，价格：").append(course.getPrice() == null ? "-" : course.getPrice())
                        .append("，学习时长：").append(course.getDuration() == null ? "-" : course.getDuration()).append("天\n");
            }
        } catch (Exception error) {
            log.warn("Customer service course lookup failed. prompt={}", prompt, error);
            builder.append("课程查询结果：暂时查询失败。\n");
        }
    }

    private void appendSchools(StringBuilder builder, String prompt) {
        try {
            SchoolQuery query = new SchoolQuery();
            query.setCity(extractCity(prompt));
            List<School> schools = courseTools.querySchool(query);
            if (schools == null || schools.isEmpty()) {
                builder.append("校区查询结果：暂无匹配校区。\n");
                return;
            }
            builder.append("校区查询结果：\n");
            for (School school : schools) {
                builder.append("- ")
                        .append(valueOrDash(school.getSchoolName()))
                        .append("，城市：").append(valueOrDash(school.getCity()))
                        .append("\n");
            }
        } catch (Exception error) {
            log.warn("Customer service school lookup failed. prompt={}", prompt, error);
            builder.append("校区查询结果：暂时查询失败。\n");
        }
    }

    private boolean looksLikeCourseQuestion(String prompt) {
        return prompt.contains("课程") || prompt.contains("编程") || prompt.contains("设计") || prompt.contains("自媒体");
    }

    private boolean looksLikeSchoolQuestion(String prompt) {
        return prompt.contains("校区") || prompt.contains("学校") || prompt.contains("我在") || extractCity(prompt) != null;
    }

    private String extractCourseType(String prompt) {
        if (prompt.contains("编程")) {
            return "编程";
        }
        if (prompt.contains("设计")) {
            return "设计";
        }
        if (prompt.contains("自媒体")) {
            return "自媒体";
        }
        return null;
    }

    private String extractCity(String prompt) {
        String[] cities = {"北京", "上海", "广州", "深圳", "杭州", "南京", "成都", "武汉", "西安", "郑州", "长沙"};
        for (String city : cities) {
            if (prompt.contains(city)) {
                return city;
            }
        }
        return null;
    }

    private String valueOrDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
