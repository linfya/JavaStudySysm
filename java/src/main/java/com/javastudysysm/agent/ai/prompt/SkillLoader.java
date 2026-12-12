package com.javastudysysm.agent.ai.prompt;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 启动时加载 classpath:skills/{name}/SKILL.md，作为各 Agent 的系统提示词。
 * <p>
 * 文件格式：可选的 YAML frontmatter（--- 包裹的 name/description/version）+ 正文提示词。
 */
@Slf4j
@Component
public class SkillLoader {

    private static final String SKILL_PATTERN = "classpath*:skills/*/SKILL.md";
    private static final String FRONTMATTER_DELIMITER = "---";

    private final Map<String, Skill> skills = new LinkedHashMap<>();

    @PostConstruct
    public void load() throws IOException {
        Resource[] resources = new PathMatchingResourcePatternResolver().getResources(SKILL_PATTERN);
        for (Resource resource : resources) {
            String raw = resource.getContentAsString(StandardCharsets.UTF_8);
            Skill skill = parse(raw, resolveDirectoryName(resource));
            skills.put(skill.name(), skill);
        }
        log.info("已加载 {} 个技能提示词：{}", skills.size(), skills.keySet());
    }

    public Optional<Skill> find(String name) {
        return Optional.ofNullable(skills.get(name));
    }

    /**
     * 获取技能提示词，不存在时抛出异常，避免静默使用空提示词。
     */
    public String getPrompt(String name) {
        return find(name)
                .map(Skill::prompt)
                .orElseThrow(() -> new IllegalStateException("未找到技能提示词：" + name));
    }

    public boolean exists(String name) {
        return skills.containsKey(name);
    }

    public Map<String, Skill> all() {
        return Collections.unmodifiableMap(skills);
    }

    private Skill parse(String raw, String fallbackName) {
        String content = raw.replace("\r\n", "\n").stripLeading();
        Map<String, String> meta = new LinkedHashMap<>();
        String body = content;

        if (content.startsWith(FRONTMATTER_DELIMITER)) {
            int end = content.indexOf("\n" + FRONTMATTER_DELIMITER, FRONTMATTER_DELIMITER.length());
            if (end > 0) {
                String header = content.substring(FRONTMATTER_DELIMITER.length(), end);
                for (String line : header.split("\n")) {
                    int colon = line.indexOf(':');
                    if (colon > 0) {
                        meta.put(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
                    }
                }
                body = content.substring(end + FRONTMATTER_DELIMITER.length() + 1);
            }
        }

        String name = StringUtils.hasText(meta.get("name")) ? meta.get("name") : fallbackName;
        return new Skill(name, meta.getOrDefault("description", ""), meta.getOrDefault("version", ""), body.trim());
    }

    private String resolveDirectoryName(Resource resource) throws IOException {
        String path = resource.getURL().getPath();
        String[] parts = path.split("/");
        return parts.length >= 2 ? parts[parts.length - 2] : "unknown";
    }

    public record Skill(String name, String description, String version, String prompt) {
    }
}
