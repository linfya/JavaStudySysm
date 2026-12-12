package com.javastudysysm.agent.ai.rag;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.rag")
public class RagProperties {

    private boolean enabled = true;
    private String indexName = "idx:java_knowledge";
    private String keyPrefix = "rag:knowledge:";
    private String embeddingModel = "text-embedding-v3";
    private int embeddingDimensions = 1024;
    private double similarityThreshold = 0.45;
    private int topK = 4;
}
