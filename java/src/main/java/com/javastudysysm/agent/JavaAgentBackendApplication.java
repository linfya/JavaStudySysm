package com.javastudysysm.agent;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
@MapperScan("com.javastudysysm.agent.mapper")
public class JavaAgentBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(JavaAgentBackendApplication.class, args);
    }
}
