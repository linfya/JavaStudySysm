package com.javastudysysm.agent.ai.rag;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Markdown 知识库智能切片器：按段落边界切分并保留重叠窗口，避免把代码块和概念定义生硬截断。
 */
@Component
public class KnowledgeChunker {

    private static final int DEFAULT_MAX_CHARS = 450;
    private static final int DEFAULT_OVERLAP_CHARS = 60;

    public List<String> split(String title, String summary, String markdown) {
        return split(title, summary, markdown, DEFAULT_MAX_CHARS, DEFAULT_OVERLAP_CHARS);
    }

    public List<String> split(String title, String summary, String markdown, int maxChars, int overlapChars) {
        StringBuilder full = new StringBuilder();
        if (StringUtils.hasText(title)) {
            full.append("# ").append(title.trim()).append("\n\n");
        }
        if (StringUtils.hasText(summary)) {
            full.append(summary.trim()).append("\n\n");
        }
        if (StringUtils.hasText(markdown)) {
            full.append(markdown.replace("\r\n", "\n").trim());
        }

        String text = full.toString().trim();
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        if (text.length() <= maxChars) {
            return List.of(text);
        }

        String[] paragraphs = text.split("\n{2,}");
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String rawPara : paragraphs) {
            String para = rawPara.trim();
            if (para.isEmpty()) {
                continue;
            }
            if (current.length() > 0 && current.length() + para.length() + 2 > maxChars) {
                chunks.add(current.toString().trim());
                String prev = current.toString();
                String tail = prev.length() > overlapChars ? prev.substring(prev.length() - overlapChars).trim() : prev;
                current = new StringBuilder();
                if (!tail.isEmpty()) {
                    current.append(tail).append("\n\n");
                }
            }

            if (para.length() > maxChars) {
                int step = Math.max(100, maxChars - overlapChars);
                for (int start = 0; start < para.length(); start += step) {
                    int end = Math.min(para.length(), start + maxChars);
                    chunks.add(para.substring(start, end).trim());
                    if (end >= para.length()) {
                        break;
                    }
                }
                current = new StringBuilder();
            } else {
                if (current.length() > 0) {
                    current.append("\n\n");
                }
                current.append(para);
            }
        }

        if (current.length() > 0) {
            chunks.add(current.toString().trim());
        }
        return chunks;
    }
}
