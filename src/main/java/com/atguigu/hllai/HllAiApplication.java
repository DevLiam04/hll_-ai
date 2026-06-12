package com.atguigu.hllai;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@MapperScan("com.atguigu.hllai.mapper")
@SpringBootApplication
public class HllAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(HllAiApplication.class, args);
    }

}
