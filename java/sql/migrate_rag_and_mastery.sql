USE `java_study_system`;

-- =========================
-- 10. 知识点画像与 RAG 向量切片域
-- =========================

CREATE TABLE IF NOT EXISTS `knowledge_point` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '知识点ID',
  `code` VARCHAR(64) NOT NULL COMMENT '知识点编码',
  `name` VARCHAR(100) NOT NULL COMMENT '知识点名称',
  `category_code` VARCHAR(64) NOT NULL COMMENT '所属知识大类编码',
  `description` VARCHAR(300) DEFAULT NULL COMMENT '知识点说明',
  `sort_no` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '排序号',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_knowledge_point_code` (`code`),
  KEY `idx_knowledge_point_category` (`category_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Java 核心知识点字典表（用于掌握度画像与雷达图）';

CREATE TABLE IF NOT EXISTS `learner_mastery` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  `knowledge_point_id` BIGINT UNSIGNED NOT NULL COMMENT '知识点ID',
  `mastery` DECIMAL(4,3) NOT NULL DEFAULT 0.300 COMMENT '掌握度（0.000~1.000）',
  `evidence_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '累计交互/练习证据次数',
  `correct_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '正向表现次数',
  `wrong_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '薄弱/错误次数',
  `last_evidence_summary` VARCHAR(300) DEFAULT NULL COMMENT '最近一次画像评估摘要',
  `last_practiced_at` DATETIME DEFAULT NULL COMMENT '最近学习/练习时间',
  `next_review_at` DATETIME DEFAULT NULL COMMENT '基于遗忘曲线推荐的下次复习时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_learner_mastery_user_point` (`user_id`, `knowledge_point_id`),
  KEY `idx_learner_mastery_user_review` (`user_id`, `next_review_at`),
  CONSTRAINT `fk_learner_mastery_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_learner_mastery_point` FOREIGN KEY (`knowledge_point_id`) REFERENCES `knowledge_point` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习者知识点掌握度画像表';

CREATE TABLE IF NOT EXISTS `knowledge_chunk` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '切片ID',
  `topic_id` BIGINT UNSIGNED NOT NULL COMMENT '所属知识库条目ID',
  `chunk_no` INT UNSIGNED NOT NULL COMMENT '条目内切片序号',
  `title` VARCHAR(200) NOT NULL COMMENT '知识点标题',
  `content` TEXT NOT NULL COMMENT '切片正文内容',
  `embedding_ref` VARCHAR(128) DEFAULT NULL COMMENT 'Redis Stack 向量文档ID',
  `indexed_at` DATETIME DEFAULT NULL COMMENT '向量入库时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_knowledge_chunk_topic_no` (`topic_id`, `chunk_no`),
  KEY `idx_knowledge_chunk_topic` (`topic_id`),
  CONSTRAINT `fk_knowledge_chunk_topic` FOREIGN KEY (`topic_id`) REFERENCES `knowledge_topic` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识库 RAG 向量切片表';

-- 预置 12 个 Java 核心知识体系维度（幂等写入）
INSERT IGNORE INTO `knowledge_point` (`code`, `name`, `category_code`, `description`, `sort_no`) VALUES
('java-syntax', '基础语法与类型', 'syntax', '基本数据类型、流程控制、数组、字符串与常用工具类', 1),
('oop', '面向对象与设计', 'oop', '封装、继承、多态、抽象类、接口与常见设计模式', 2),
('collections', '集合框架与数据结构', 'collections', 'List、Set、Map（HashMap/ConcurrentHashMap）底层原理与选型', 3),
('generics-reflect', '泛型、注解与反射', 'advanced', '泛型擦除、自定义注解、动态代理与反射机制', 4),
('exception-io', '异常处理与 I/O', 'io', '异常体系、try-with-resources、字节/字符流与 NIO 基础', 5),
('lambda-stream', 'Lambda 与 Stream', 'functional', '函数式接口、Optional 与 Stream 流式数据处理', 6),
('concurrency', '多线程与并发', 'concurrency', '线程生命周期、synchronized、Lock、JMM、线程池与 CompletableFuture', 7),
('jvm', 'JVM 与性能调优', 'jvm', '运行时数据区、类加载机制、垃圾回收器与常见排查工具', 8),
('mysql-jdbc', 'MySQL 与事务', 'database', 'SQL 优化、B+Tree 索引、MVCC、锁机制与事务隔离级别', 9),
('spring-boot', 'Spring 与 Spring Boot', 'spring', 'IoC 容器、AOP、Bean 生命周期、自动装配与 REST 接口开发', 10),
('mybatis', 'MyBatis 持久层', 'spring', 'Mapper 映射、动态 SQL、缓存机制与 MyBatis-Plus 实践', 11),
('redis-cache', 'Redis 与分布式缓存', 'middleware', '数据结构、持久化、缓存穿透/击穿/雪崩与分布式锁', 12);
