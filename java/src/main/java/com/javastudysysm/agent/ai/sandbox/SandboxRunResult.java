package com.javastudysysm.agent.ai.sandbox;

/**
 * Java 代码沙箱执行结果。
 */
public record SandboxRunResult(
        boolean executed,
        String executionMode,
        boolean compiled,
        boolean success,
        boolean timedOut,
        int exitCode,
        String mainClass,
        String stdout,
        String stderr,
        long latencyMs,
        String summary
) {

    public static final String MODE_DOCKER = "DOCKER";
    public static final String MODE_LOCAL_PROCESS = "LOCAL_PROCESS";
    public static final String MODE_BLOCKED = "BLOCKED";
    public static final String MODE_SKIPPED = "SKIPPED";

    public static SandboxRunResult skipped(String reason) {
        return new SandboxRunResult(false, MODE_SKIPPED, false, false, false, -1, null, "", "", 0L, reason);
    }

    public static SandboxRunResult blocked(String reason) {
        return new SandboxRunResult(false, MODE_BLOCKED, false, false, false, -1, null, "", reason, 0L, reason);
    }
}
