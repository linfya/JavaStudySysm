package com.javastudysysm.agent.ai.sandbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Docker Java 安全代码执行沙箱。
 * <p>
 * 优先通过隔离 Docker 容器（{@code --network none}、内存/CPU/PIDs 上限与超时强杀）编译并运行用户 Java 代码；
 * 当宿主机暂未启动 Docker 时，若开启 {@code allowLocalFallback}，则在静态危险 API 拦截通过后，降级为独立限时子进程执行。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DockerJavaSandbox {

    private static final int MAX_OUTPUT_BYTES = 8192;
    private static final long DOCKER_CHECK_CACHE_MS = 30_000L;

    private static final Pattern PUBLIC_CLASS_PATTERN = Pattern.compile("\\bpublic\\s+class\\s+([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern ANY_CLASS_PATTERN = Pattern.compile("\\bclass\\s+([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern PACKAGE_PATTERN = Pattern.compile("(?m)^\\s*package\\s+[^;]+;\\s*$");

    private static final List<Pattern> FORBIDDEN_PATTERNS = List.of(
            Pattern.compile("\\bRuntime\\.getRuntime\\b"),
            Pattern.compile("\\bProcessBuilder\\b"),
            Pattern.compile("\\bjava\\.nio\\.file\\b"),
            Pattern.compile("\\bjava\\.io\\.File\\b"),
            Pattern.compile("\\bjava\\.net\\."),
            Pattern.compile("\\bjavax\\.script\\."),
            Pattern.compile("\\bSystem\\.exit\\b"),
            Pattern.compile("\\bFiles\\.(delete|write|read|walk|list|move|copy)\\b")
    );

    private final SandboxProperties properties;

    private volatile Boolean dockerAvailableCache;
    private volatile Boolean imageReadyCache;
    private volatile long dockerCheckedAt;

    public SandboxStatus getStatus() {
        if (!properties.isEnabled()) {
            return new SandboxStatus(false, false, false, properties.isAllowLocalFallback(),
                    properties.getImage(), "代码沙箱已通过配置关闭");
        }
        boolean dockerReady = isDockerAvailable();
        boolean imageReady = dockerReady && isDockerImagePresent();
        String msg;
        if (dockerReady && imageReady) {
            msg = "Docker 容器隔离沙箱就绪（" + properties.getImage() + "）";
        } else if (dockerReady) {
            msg = "Docker 已运行，但本地缺少镜像 " + properties.getImage() + "，请先执行 docker pull " + properties.getImage();
        } else if (properties.isAllowLocalFallback()) {
            msg = "Docker 守护进程未运行，当前使用受限本地 JDK 子进程沙箱";
        } else {
            msg = "Docker 守护进程不可用，沙箱已跳过";
        }
        return new SandboxStatus(true, dockerReady, imageReady, properties.isAllowLocalFallback(), properties.getImage(), msg);
    }

    public SandboxRunResult runJavaCode(String rawCode, String stdin) {
        if (!properties.isEnabled()) {
            return SandboxRunResult.skipped("代码沙箱未启用");
        }
        if (!StringUtils.hasText(rawCode)) {
            return SandboxRunResult.skipped("代码内容为空");
        }

        String cleanedCode = stripPackageDeclaration(rawCode.trim());
        String mainClass = extractMainClassName(cleanedCode);
        boolean dockerReady = isDockerAvailable();
        boolean useDocker = dockerReady && isDockerImagePresent();

        if (!useDocker && !properties.isAllowLocalFallback()) {
            return SandboxRunResult.skipped(dockerReady
                    ? "本地缺少 Docker 镜像 " + properties.getImage() + "，请先执行 docker pull " + properties.getImage()
                    : "Docker 不可用且未开启本地降级");
        }

        if (!useDocker) {
            String violation = detectForbiddenApi(cleanedCode);
            if (violation != null) {
                return SandboxRunResult.blocked("安全拦截：本地沙箱禁止调用受限系统 API（" + violation + "）");
            }
        }

        Path workDir = null;
        long startMs = System.currentTimeMillis();
        try {
            workDir = Files.createTempDirectory("java-study-sandbox-" + UUID.randomUUID().toString().substring(0, 8));
            Path sourceFile = workDir.resolve(mainClass + ".java");
            Files.writeString(sourceFile, cleanedCode, StandardCharsets.UTF_8);

            if (useDocker) {
                return executeInDocker(workDir, mainClass, stdin, startMs);
            }
            return executeInLocalProcess(workDir, mainClass, stdin, startMs);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            log.warn("沙箱执行异常：{}", ex.getMessage());
            return new SandboxRunResult(false,
                    useDocker ? SandboxRunResult.MODE_DOCKER : SandboxRunResult.MODE_LOCAL_PROCESS,
                    false, false, false, -1, mainClass, "", ex.getMessage(), latencyMs,
                    "沙箱执行失败：" + ex.getMessage());
        } finally {
            deleteQuietly(workDir);
        }
    }

    private SandboxRunResult executeInDocker(Path workDir, String mainClass, String stdin, long startMs) throws Exception {
        String mountPath = workDir.toAbsolutePath().toString();
        // 先编译后运行，若编译失败则以特殊退出码 101 区分
        String shellCmd = "javac -encoding UTF-8 " + mainClass + ".java 2>&1 || exit 101; "
                + "java -Xmx128m -Dfile.encoding=UTF-8 " + mainClass;

        List<String> command = List.of(
                properties.getDockerBin(), "run", "--rm",
                "--network", "none",
                "--read-only",
                "--cap-drop=ALL",
                "--tmpfs", "/tmp:rw,size=64m",
                "--memory", properties.getMemoryLimit(),
                "--cpus", properties.getCpuLimit(),
                "--pids-limit", "64",
                "-i",
                "-v", mountPath + ":/work",
                "-w", "/work",
                properties.getImage(),
                "sh", "-c", shellCmd
        );

        ProcessOutcome outcome = runProcess(command, workDir, stdin, properties.getTimeoutSeconds());
        long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);

        if (outcome.timedOut()) {
            return new SandboxRunResult(true, SandboxRunResult.MODE_DOCKER, true, false, true, -1, mainClass,
                    outcome.stdout(), "执行超时（超过 " + properties.getTimeoutSeconds() + " 秒限制）", latencyMs,
                    "Docker 沙箱执行超时");
        }
        if (outcome.exitCode() == 101) {
            return new SandboxRunResult(true, SandboxRunResult.MODE_DOCKER, false, false, false, 101, mainClass,
                    "", firstNonBlank(outcome.stderr(), outcome.stdout()), latencyMs,
                    "编译失败（请检查语法与类型）");
        }
        boolean ok = outcome.exitCode() == 0;
        return new SandboxRunResult(true, SandboxRunResult.MODE_DOCKER, true, ok, false, outcome.exitCode(), mainClass,
                outcome.stdout(), outcome.stderr(), latencyMs,
                ok ? "Docker 沙箱编译运行通过" : "运行异常（退出码 " + outcome.exitCode() + "）");
    }

    private SandboxRunResult executeInLocalProcess(Path workDir, String mainClass, String stdin, long startMs) throws Exception {
        String javacBin = resolveJdkTool("javac");
        String javaBin = resolveJdkTool("java");

        ProcessOutcome compile = runProcess(
                List.of(javacBin, "-encoding", "UTF-8", mainClass + ".java"),
                workDir, null, properties.getTimeoutSeconds()
        );
        if (compile.timedOut() || compile.exitCode() != 0) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            String err = compile.timedOut() ? "编译超时" : firstNonBlank(compile.stderr(), compile.stdout());
            return new SandboxRunResult(true, SandboxRunResult.MODE_LOCAL_PROCESS, false, false, compile.timedOut(),
                    compile.exitCode(), mainClass, "", err, latencyMs, "编译失败（请检查语法与类名）");
        }

        ProcessOutcome run = runProcess(
                List.of(javaBin, "-Xmx128m", "-Dfile.encoding=UTF-8", "-cp", workDir.toAbsolutePath().toString(), mainClass),
                workDir, stdin, properties.getTimeoutSeconds()
        );
        long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
        if (run.timedOut()) {
            return new SandboxRunResult(true, SandboxRunResult.MODE_LOCAL_PROCESS, true, false, true, -1, mainClass,
                    run.stdout(), "运行超时（超过 " + properties.getTimeoutSeconds() + " 秒限制）", latencyMs,
                    "程序运行超时（可能存在死循环）");
        }
        boolean ok = run.exitCode() == 0;
        return new SandboxRunResult(true, SandboxRunResult.MODE_LOCAL_PROCESS, true, ok, false, run.exitCode(), mainClass,
                run.stdout(), run.stderr(), latencyMs,
                ok ? "编译并运行通过" : "运行时抛出异常（退出码 " + run.exitCode() + "）");
    }

    private ProcessOutcome runProcess(List<String> command, Path workDir, String stdin, int timeoutSeconds) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(workDir.toFile());
        Process process = pb.start();

        if (StringUtils.hasText(stdin)) {
            try (OutputStream os = process.getOutputStream()) {
                os.write(stdin.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        } else {
            process.getOutputStream().close();
        }

        StringBuilder outBuf = new StringBuilder();
        StringBuilder errBuf = new StringBuilder();
        Thread outThread = Thread.startVirtualThread(() -> readLimited(process.getInputStream(), outBuf));
        Thread errThread = Thread.startVirtualThread(() -> readLimited(process.getErrorStream(), errBuf));

        boolean finished = process.waitFor(Math.max(2, timeoutSeconds), TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            outThread.join(500);
            errThread.join(500);
            return new ProcessOutcome(-1, true, outBuf.toString().trim(), errBuf.toString().trim());
        }

        outThread.join(1000);
        errThread.join(1000);
        return new ProcessOutcome(process.exitValue(), false, outBuf.toString().trim(), errBuf.toString().trim());
    }

    private void readLimited(InputStream in, StringBuilder target) {
        try (in) {
            byte[] buf = new byte[1024];
            int total = 0;
            int read;
            while ((read = in.read(buf)) != -1) {
                if (total < MAX_OUTPUT_BYTES) {
                    int allowed = Math.min(read, MAX_OUTPUT_BYTES - total);
                    target.append(new String(buf, 0, allowed, StandardCharsets.UTF_8));
                    total += allowed;
                    if (total >= MAX_OUTPUT_BYTES) {
                        target.append("\n...[输出已截断]");
                    }
                }
            }
        } catch (IOException ignored) {
        }
    }

    boolean isDockerAvailable() {
        long now = System.currentTimeMillis();
        if (dockerAvailableCache != null && now - dockerCheckedAt < DOCKER_CHECK_CACHE_MS) {
            return dockerAvailableCache;
        }
        boolean available = false;
        try {
            Process p = new ProcessBuilder(properties.getDockerBin(), "info", "--format", "{{.ServerVersion}}")
                    .redirectErrorStream(true)
                    .start();
            available = p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0;
            if (!available) {
                p.destroyForcibly();
            }
        } catch (Exception ignored) {
            available = false;
        }
        dockerAvailableCache = available;
        imageReadyCache = available ? checkDockerImagePresent() : false;
        dockerCheckedAt = now;
        return available;
    }

    boolean isDockerImagePresent() {
        if (imageReadyCache == null) {
            isDockerAvailable();
        }
        return Boolean.TRUE.equals(imageReadyCache);
    }

    private boolean checkDockerImagePresent() {
        try {
            Process p = new ProcessBuilder(properties.getDockerBin(), "image", "inspect", properties.getImage())
                    .redirectErrorStream(true)
                    .start();
            boolean ok = p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0;
            if (!ok) {
                p.destroyForcibly();
            }
            return ok;
        } catch (Exception ignored) {
            return false;
        }
    }

    String extractMainClassName(String code) {
        Matcher publicMatcher = PUBLIC_CLASS_PATTERN.matcher(code);
        if (publicMatcher.find()) {
            return publicMatcher.group(1);
        }
        Matcher anyMatcher = ANY_CLASS_PATTERN.matcher(code);
        if (anyMatcher.find()) {
            return anyMatcher.group(1);
        }
        return "Main";
    }

    String stripPackageDeclaration(String code) {
        return PACKAGE_PATTERN.matcher(code).replaceAll("").trim();
    }

    String detectForbiddenApi(String code) {
        for (Pattern pattern : FORBIDDEN_PATTERNS) {
            Matcher m = pattern.matcher(code);
            if (m.find()) {
                return m.group();
            }
        }
        return null;
    }

    private String resolveJdkTool(String tool) {
        String javaHome = System.getProperty("java.home");
        if (StringUtils.hasText(javaHome)) {
            boolean isWindows = System.getProperty("os.name", "").toLowerCase().contains("win");
            Path candidate = Path.of(javaHome, "bin", isWindows ? tool + ".exe" : tool);
            if (Files.exists(candidate)) {
                return candidate.toAbsolutePath().toString();
            }
        }
        return tool;
    }

    private String firstNonBlank(String a, String b) {
        if (StringUtils.hasText(a)) {
            return a;
        }
        return b == null ? "" : b;
    }

    private void deleteQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    private record ProcessOutcome(int exitCode, boolean timedOut, String stdout, String stderr) {
    }

    public record SandboxStatus(
            boolean enabled,
            boolean dockerAvailable,
            boolean imageReady,
            boolean localFallbackAllowed,
            String dockerImage,
            String message
    ) {
    }
}
