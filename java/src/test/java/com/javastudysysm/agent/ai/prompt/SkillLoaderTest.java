package com.javastudysysm.agent.ai.prompt;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SkillLoaderTest {

    @Test
    void shouldLoadAllClasspathSkillsWithoutBackdoor() throws IOException {
        SkillLoader loader = new SkillLoader();
        loader.load();

        assertThat(loader.all().keySet())
                .contains("java-tutor", "code-generate", "code-fix", "code-optimize",
                        "router", "reviewer", "planner-chat", "examiner-chat", "profiler");
        assertThat(loader.getPrompt("java-tutor"))
                .contains("Java 学习智能体")
                .doesNotContain("/star")
                .doesNotContain("---");
        assertThatThrownBy(() -> loader.getPrompt("not-exist"))
                .isInstanceOf(IllegalStateException.class);
    }
}
