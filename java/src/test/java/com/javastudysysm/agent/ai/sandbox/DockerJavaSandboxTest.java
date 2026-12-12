package com.javastudysysm.agent.ai.sandbox;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DockerJavaSandboxTest {

    @Test
    void shouldCompileAndRunValidJavaCode() {
        SandboxProperties props = new SandboxProperties();
        props.setEnabled(true);
        props.setAllowLocalFallback(true);
        props.setDockerBin("non-existent-docker-binary-for-unit-test");
        DockerJavaSandbox sandbox = new DockerJavaSandbox(props);

        String code = """
                package com.demo;
                public class HelloDemo {
                    public static void main(String[] args) {
                        System.out.println("Hello Sandbox 2026");
                    }
                }
                """;
        SandboxRunResult result = sandbox.runJavaCode(code, null);

        assertThat(result.executed()).isTrue();
        assertThat(result.compiled()).isTrue();
        assertThat(result.success()).isTrue();
        assertThat(result.exitCode()).isZero();
        assertThat(result.stdout()).isEqualTo("Hello Sandbox 2026");
    }

    @Test
    void shouldReportCompileFailureOnBrokenJavaSyntax() {
        SandboxProperties props = new SandboxProperties();
        props.setEnabled(true);
        props.setAllowLocalFallback(true);
        props.setDockerBin("non-existent-docker-binary-for-unit-test");
        DockerJavaSandbox sandbox = new DockerJavaSandbox(props);

        SandboxRunResult result = sandbox.runJavaCode("public class Broken { public static void main(String[] args) { int a = \"oops\"; } }", null);

        assertThat(result.executed()).isTrue();
        assertThat(result.compiled()).isFalse();
        assertThat(result.success()).isFalse();
        assertThat(result.stderr()).isNotBlank();
    }

    @Test
    void shouldBlockDangerousSystemApiInLocalFallbackMode() {
        SandboxProperties props = new SandboxProperties();
        props.setEnabled(true);
        props.setAllowLocalFallback(true);
        props.setDockerBin("non-existent-docker-binary-for-unit-test");
        DockerJavaSandbox sandbox = new DockerJavaSandbox(props);

        SandboxRunResult result = sandbox.runJavaCode(
                "public class Evil { public static void main(String[] args) throws Exception { Runtime.getRuntime().exec(\"whoami\"); } }",
                null
        );

        assertThat(result.executed()).isFalse();
        assertThat(result.executionMode()).isEqualTo(SandboxRunResult.MODE_BLOCKED);
    }
}
