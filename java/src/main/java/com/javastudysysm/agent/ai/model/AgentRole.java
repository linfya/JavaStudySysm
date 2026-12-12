package com.javastudysysm.agent.ai.model;

/**
 * 多 Agent 系统中的标准角色定义。
 * 每个角色可在 {@code app.ai.roles.<code()>} 下独立绑定模型厂商、模型名与温度参数。
 */
public enum AgentRole {

    ROUTER("router", "总控路由 Agent", "识别用户意图并决定由哪些专家协同处理"),
    TUTOR("tutor", "Java 导师 Agent", "负责概念讲解、知识点答疑与学习引导"),
    CODER("coder", "代码专家 Agent", "负责 Java 代码生成、排错修复与性能优化"),
    REVIEWER("reviewer", "代码审查 Agent", "审查代码正确性、边界条件与质量并决定是否打回重写"),
    PLANNER("planner", "学习规划 Agent", "结合画像、错题与目标制定结构化学习计划"),
    EXAMINER("examiner", "出题批改 Agent", "负责题目评分、错因分析与针对性出题"),
    PROFILER("profiler", "学习画像 Agent", "异步提取交互证据并更新知识点掌握度");

    private final String code;
    private final String displayName;
    private final String responsibility;

    AgentRole(String code, String displayName, String responsibility) {
        this.code = code;
        this.displayName = displayName;
        this.responsibility = responsibility;
    }

    public String code() {
        return code;
    }

    public String displayName() {
        return displayName;
    }

    public String responsibility() {
        return responsibility;
    }

    public static AgentRole fromSkillCode(String skillCode) {
        if (skillCode == null) {
            return TUTOR;
        }
        return switch (skillCode) {
            case "code-generate", "code-fix", "code-optimize" -> CODER;
            case "java-tutor" -> TUTOR;
            default -> TUTOR;
        };
    }
}
