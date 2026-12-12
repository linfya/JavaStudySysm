package com.javastudysysm.agent.ai.rag;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.embedding.DashScopeEmbeddingModel;
import com.alibaba.cloud.ai.dashscope.embedding.DashScopeEmbeddingOptions;
import com.javastudysysm.agent.config.AppProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.JedisPooled;

import java.util.Optional;

/**
 * Redis Stack 向量库持有者（基于 DashScope Embedding + RediSearch HNSW）。
 * <p>
 * 容错设计：若本地未启动 Redis Stack、未开启 RediSearch 模块或未配置 DashScope Key，
 * 则记录警告并标记不可用，自动降级为 MySQL 关键词检索，绝不阻塞应用启动。
 */
@Slf4j
@Component
public class RagVectorStoreHolder {

    private final RagProperties ragProperties;
    private final AppProperties appProperties;
    private final String redisHost;
    private final int redisPort;
    private final String redisPassword;

    private volatile JedisPooled jedisPooled;
    private volatile RedisVectorStore vectorStore;
    private volatile String statusMessage = "未初始化";

    public RagVectorStoreHolder(RagProperties ragProperties,
                                AppProperties appProperties,
                                @Value("${spring.data.redis.host:localhost}") String redisHost,
                                @Value("${spring.data.redis.port:6379}") int redisPort,
                                @Value("${spring.data.redis.password:}") String redisPassword) {
        this.ragProperties = ragProperties;
        this.appProperties = appProperties;
        this.redisHost = redisHost;
        this.redisPort = redisPort;
        this.redisPassword = redisPassword;
    }

    @PostConstruct
    public void init() {
        if (!ragProperties.isEnabled()) {
            statusMessage = "已通过配置关闭";
            return;
        }
        String apiKey = appProperties.getQwen() != null ? appProperties.getQwen().getApiKey() : null;
        if (!StringUtils.hasText(apiKey)) {
            statusMessage = "缺少 DashScope API Key，无法生成向量";
            log.warn("RAG 向量库未激活：{}", statusMessage);
            return;
        }

        try {
            DefaultJedisClientConfig.Builder clientConfig = DefaultJedisClientConfig.builder()
                    .database(0)
                    .connectionTimeoutMillis(3000)
                    .socketTimeoutMillis(5000);
            if (StringUtils.hasText(redisPassword)) {
                clientConfig.password(redisPassword);
            }
            JedisPooled jedis = new JedisPooled(new HostAndPort(redisHost, redisPort), clientConfig.build());

            DashScopeEmbeddingOptions options = new DashScopeEmbeddingOptions();
            options.setModel(ragProperties.getEmbeddingModel());
            options.setDimensions(ragProperties.getEmbeddingDimensions());

            DashScopeEmbeddingModel embeddingModel = new DashScopeEmbeddingModel(
                    DashScopeApi.builder().apiKey(apiKey.trim()).build(),
                    MetadataMode.EMBED,
                    options
            );

            RedisVectorStore store = RedisVectorStore.builder(jedis, embeddingModel)
                    .indexName(ragProperties.getIndexName())
                    .prefix(ragProperties.getKeyPrefix())
                    .metadataFields(
                            RedisVectorStore.MetadataField.tag("topicId"),
                            RedisVectorStore.MetadataField.text("title"),
                            RedisVectorStore.MetadataField.tag("difficulty")
                    )
                    .initializeSchema(true)
                    .build();
            store.afterPropertiesSet();

            this.jedisPooled = jedis;
            this.vectorStore = store;
            this.statusMessage = "Redis Stack 向量检索已就绪";
            log.info("RAG Redis Stack 向量库已初始化成功，index={}, model={}",
                    ragProperties.getIndexName(), ragProperties.getEmbeddingModel());
        } catch (Exception ex) {
            statusMessage = "降级模式（Redis Stack 暂不可用：" + ex.getMessage() + "）";
            log.warn("RAG Redis Stack 向量库初始化失败，将自动降级为 MySQL 关键词检索：{}", ex.getMessage());
        }
    }

    @PreDestroy
    public void destroy() {
        if (jedisPooled != null) {
            try {
                jedisPooled.close();
            } catch (Exception ignored) {
            }
        }
    }

    public Optional<VectorStore> getVectorStore() {
        return Optional.ofNullable(vectorStore);
    }

    public boolean isReady() {
        return vectorStore != null;
    }

    public String getStatusMessage() {
        return statusMessage;
    }
}
