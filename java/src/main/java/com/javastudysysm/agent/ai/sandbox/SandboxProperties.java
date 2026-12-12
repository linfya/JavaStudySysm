package com.javastudysysm.agent.ai.sandbox;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.sandbox")
public class SandboxProperties {

    private boolean enabled = true;
    private String dockerBin = "docker";
    private String image = "eclipse-temurin:21-jdk-alpine";
    private int timeoutSeconds = 8;
    private String memoryLimit = "256m";
    private String cpuLimit = "0.5";
    /**
     * 当本机未启动 Docker 守护进程时，是否允许降级为带静态安全拦截的独立子进程编译运行（仅建议本地/答辩演示环境开启）。
     */
    private boolean allowLocalFallback = true;
}
