package com.atguigu.hllai.entity.query;

import lombok.Data;
import org.springframework.ai.tool.annotation.ToolParam;

@Data
public class addCourseReservation {
    @ToolParam(required = true,description = "学生姓名")
    private String studentName;
    @ToolParam(required = true,description = "预约课程")
    private String course;
    @ToolParam(required = true,description = "联系方式")
    private String contactInfo;
    @ToolParam(required = true,description = "预约校区")
    private String school;
    @ToolParam(required = false,description = "备注")
    private String remark;
}
