package com.atguigu.hllai.entity.query;

import lombok.Data;
import org.springframework.ai.tool.annotation.ToolParam;

@Data
public class SchoolQuery {
    @ToolParam(required = false,description = "学校名称")
    private String schoolName;
    @ToolParam(required = false,description = "城市位置")
    private String city;
}
