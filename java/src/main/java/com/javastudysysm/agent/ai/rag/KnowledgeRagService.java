package com.javastudysysm.agent.ai.rag;

import com.javastudysysm.agent.entity.KnowledgeChunkEntity;
import com.javastudysysm.agent.entity.KnowledgeTopicEntity;
import com.javastudysysm.agent.mapper.KnowledgeChunkMapper;
import com.javastudysysm.agent.mapper.KnowledgeTopicMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 知识库 RAG 索引与混合检索服务。
 * <p>
 * 优先走 Redis Stack 语义向量检索；当索引为空或 Redis Stack 不可用时，无缝回退到 MySQL 关键词检索。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeRagService {

    private final RagProperties ragProperties;
    private final RagVectorStoreHolder vectorStoreHolder;
    private final KnowledgeChunker chunker;
    private final KnowledgeTopicMapper knowledgeTopicMapper;
    private final KnowledgeChunkMapper knowledgeChunkMapper;
    private final AtomicBoolean reindexing = new AtomicBoolean(false);

    public RagStatus getStatus() {
        long totalTopics = safeCountTopics();
        long indexedTopics = safeCountIndexedTopics();
        long totalChunks = safeCountChunks();
        return new RagStatus(
                vectorStoreHolder.isReady(),
                vectorStoreHolder.getStatusMessage(),
                ragProperties.getIndexName(),
                ragProperties.getEmbeddingModel(),
                totalTopics,
                indexedTopics,
                totalChunks
        );
    }

    /**
     * 将平台知识库全部有效条目切片并写入 Redis Stack 向量库（同步记录到 knowledge_chunk）。
     * 内置互斥锁，防止并发重复触发造成 Embedding 费用浪费与写冲突。
     */
    public ReindexResult reindexAllTopics() {
        if (!reindexing.compareAndSet(false, true)) {
            return new ReindexResult(
                    (int) safeCountTopics(),
                    (int) safeCountIndexedTopics(),
                    (int) safeCountChunks(),
                    vectorStoreHolder.isReady(),
                    "向量索引同步正在进行中，请稍候再试"
            );
        }
        try {
            return doReindexAllTopics();
        } finally {
            reindexing.set(false);
        }
    }

    private ReindexResult doReindexAllTopics() {
        List<KnowledgeTopicEntity> topics = knowledgeTopicMapper.findAllAvailable();
        Optional<VectorStore> storeOpt = vectorStoreHolder.getVectorStore();

        int indexedTopics = 0;
        int totalChunks = 0;
        boolean vectorIndexed = storeOpt.isPresent();
        LocalDateTime now = LocalDateTime.now();

        for (KnowledgeTopicEntity topic : topics) {
            List<String> chunks = chunker.split(topic.getTitle(), topic.getSummary(), topic.getContentMarkdown());
            if (chunks.isEmpty()) {
                continue;
            }

            List<KnowledgeChunkEntity> oldChunks = safeFindChunksByTopic(topic.getId());
            if (storeOpt.isPresent() && !oldChunks.isEmpty()) {
                List<String> oldIds = oldChunks.stream()
                        .map(KnowledgeChunkEntity::getEmbeddingRef)
                        .filter(StringUtils::hasText)
                        .toList();
                if (!oldIds.isEmpty()) {
                    try {
                        storeOpt.get().delete(oldIds);
                    } catch (Exception ex) {
                        log.debug("清理旧向量文档失败（忽略继续），topicId={}: {}", topic.getId(), ex.getMessage());
                    }
                }
            }

            List<Document> docsToAdd = new ArrayList<>();
            List<KnowledgeChunkEntity> newChunkEntities = new ArrayList<>();

            for (int i = 0; i < chunks.size(); i++) {
                int chunkNo = i + 1;
                String docId = "topic-" + topic.getId() + "-chunk-" + chunkNo;
                String chunkText = chunks.get(i);

                Map<String, Object> metadata = new LinkedHashMap<>();
                metadata.put("topicId", String.valueOf(topic.getId()));
                metadata.put("title", topic.getTitle() == null ? "" : topic.getTitle());
                metadata.put("difficulty", topic.getDifficulty() == null ? "medium" : topic.getDifficulty());
                metadata.put("chunkNo", chunkNo);

                docsToAdd.add(new Document(docId, chunkText, metadata));

                KnowledgeChunkEntity entity = new KnowledgeChunkEntity();
                entity.setTopicId(topic.getId());
                entity.setChunkNo(chunkNo);
                entity.setTitle(topic.getTitle());
                entity.setContent(chunkText);
                entity.setEmbeddingRef(docId);
                entity.setIndexedAt(now);
                newChunkEntities.add(entity);
            }

            if (storeOpt.isPresent()) {
                try {
                    storeOpt.get().add(docsToAdd);
                } catch (Exception ex) {
                    vectorIndexed = false;
                    log.warn("写入 Redis Stack 向量失败，topicId={}：{}", topic.getId(), ex.getMessage());
                }
            }

            try {
                knowledgeChunkMapper.deleteByTopicId(topic.getId());
                for (KnowledgeChunkEntity entity : newChunkEntities) {
                    knowledgeChunkMapper.insert(entity);
                }
            } catch (Exception ex) {
                log.warn("同步 knowledge_chunk 失败（请确认已执行 migrate_rag_and_mastery.sql）：{}", ex.getMessage());
            }

            indexedTopics++;
            totalChunks += chunks.size();
        }

        return new ReindexResult(
                topics.size(),
                indexedTopics,
                totalChunks,
                vectorIndexed,
                vectorIndexed ? "已完成全量知识库切片与 Redis Stack 向量入库" : "已完成知识库切片（Redis Stack 暂未写入，检索将走关键词降级）"
        );
    }

    /**
     * 语义检索 + 关键词混合降级检索。
     */
    public List<RetrievedChunk> search(String query, int requestedTopK) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        int topK = Math.max(1, Math.min(requestedTopK > 0 ? requestedTopK : ragProperties.getTopK(), 8));

        // 1. 优先 Redis Stack 语义向量检索
        Optional<VectorStore> storeOpt = vectorStoreHolder.getVectorStore();
        if (storeOpt.isPresent()) {
            try {
                List<Document> docs = storeOpt.get().similaritySearch(
                        SearchRequest.builder()
                                .query(query.trim())
                                .topK(topK)
                                .similarityThreshold(ragProperties.getSimilarityThreshold())
                                .build()
                );
                if (docs != null && !docs.isEmpty()) {
                    List<RetrievedChunk> results = new ArrayList<>();
                    for (Document doc : docs) {
                        Map<String, Object> meta = doc.getMetadata();
                        Long topicId = parseLong(meta.get("topicId"));
                        String title = meta.get("title") != null ? String.valueOf(meta.get("title")) : "Java 知识点";
                        String difficulty = meta.get("difficulty") != null ? String.valueOf(meta.get("difficulty")) : null;
                        Double score = doc.getScore();
                        results.add(new RetrievedChunk(topicId, title, difficulty, doc.getText(), score, "vector"));
                    }
                    return results;
                }
            } catch (Exception ex) {
                log.warn("Redis Stack 向量检索失败，自动降级为 MySQL 关键词检索：{}", ex.getMessage());
            }
        }

        // 2. 关键词检索降级
        List<KnowledgeTopicEntity> topics = knowledgeTopicMapper.searchByKeyword(query.trim(), topK);
        List<RetrievedChunk> fallback = new ArrayList<>();
        for (KnowledgeTopicEntity topic : topics) {
            String snippet = topic.getContentMarkdown();
            if (StringUtils.hasText(snippet) && snippet.length() > 500) {
                snippet = snippet.substring(0, 500) + "...";
            }
            fallback.add(new RetrievedChunk(
                    topic.getId(),
                    topic.getTitle(),
                    topic.getDifficulty(),
                    StringUtils.hasText(snippet) ? snippet : topic.getSummary(),
                    null,
                    "keyword"
            ));
        }
        return fallback;
    }

    private long safeCountTopics() {
        try {
            return knowledgeTopicMapper.countAvailableTopics();
        } catch (Exception ex) {
            return 0L;
        }
    }

    private long safeCountIndexedTopics() {
        try {
            return knowledgeChunkMapper.countIndexedTopics();
        } catch (Exception ex) {
            return 0L;
        }
    }

    private long safeCountChunks() {
        try {
            return knowledgeChunkMapper.countAll();
        } catch (Exception ex) {
            return 0L;
        }
    }

    private List<KnowledgeChunkEntity> safeFindChunksByTopic(Long topicId) {
        try {
            return knowledgeChunkMapper.findByTopicId(topicId);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public record RetrievedChunk(
            Long topicId,
            String title,
            String difficulty,
            String content,
            Double score,
            String source
    ) {
    }

    public record RagStatus(
            boolean vectorStoreReady,
            String statusMessage,
            String indexName,
            String embeddingModel,
            long totalTopics,
            long indexedTopics,
            long totalChunks
    ) {
    }

    public record ReindexResult(
            int totalTopics,
            int indexedTopics,
            int totalChunks,
            boolean vectorIndexed,
            String message
    ) {
    }
}
