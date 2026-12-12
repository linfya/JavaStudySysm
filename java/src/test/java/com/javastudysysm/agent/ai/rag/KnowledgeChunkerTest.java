package com.javastudysysm.agent.ai.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeChunkerTest {

    @Test
    void shouldSplitLongMarkdownIntoOverlappingChunks() {
        KnowledgeChunker chunker = new KnowledgeChunker();
        String paragraph = "HashMap 在 JDK 8 中采用数组加链表加红黑树的数据结构。当链表长度达到 8 且数组长度达到 64 时树化。".repeat(4);
        String markdown = paragraph + "\n\n" + paragraph + "\n\n" + paragraph;

        List<String> chunks = chunker.split("HashMap 底层原理", "集合框架核心面试考点", markdown, 300, 40);

        assertThat(chunks.size()).isGreaterThanOrEqualTo(2);
        assertThat(chunks.get(0)).contains("HashMap 底层原理");
        assertThat(chunks).allMatch(c -> !c.isBlank());
    }
}
