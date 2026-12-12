-- Java Study System 核心库初始化脚本
-- 数据库：MySQL 8
-- 字符集：utf8mb4
-- 说明：覆盖用户、学习计划、知识库、练习、错题本、收藏、聊天、学习轨迹核心业务

CREATE DATABASE IF NOT EXISTS `java_study_system`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `java_study_system`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- =========================
-- 1. 用户域
-- =========================
DROP TABLE IF EXISTS `sys_user_tag`;
DROP TABLE IF EXISTS `sys_user`;

CREATE TABLE `sys_user` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  `email` VARCHAR(128) NOT NULL COMMENT '登录邮箱',
  `password_hash` VARCHAR(255) NOT NULL COMMENT '密码哈希值',
  `nickname` VARCHAR(64) NOT NULL COMMENT '用户昵称',
  `avatar_url` VARCHAR(512) DEFAULT NULL COMMENT '头像URL',
  `status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' COMMENT '用户状态：ACTIVE/LOCKED/DISABLED',
  `last_login_at` DATETIME DEFAULT NULL COMMENT '最后登录时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0未删除，1已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_email` (`email`),
  KEY `idx_sys_user_status` (`status`),
  KEY `idx_sys_user_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户表';

CREATE TABLE `sys_user_tag` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户标签ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  `tag_name` VARCHAR(64) NOT NULL COMMENT '标签名称',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_tag_user_tag` (`user_id`, `tag_name`),
  KEY `idx_sys_user_tag_tag_name` (`tag_name`),
  CONSTRAINT `fk_sys_user_tag_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户标签表';

-- =========================
-- 2. 学习计划域
-- =========================
DROP TABLE IF EXISTS `study_plan_task`;
DROP TABLE IF EXISTS `study_plan_phase`;
DROP TABLE IF EXISTS `study_plan`;

CREATE TABLE `study_plan` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '学习计划ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
  `title` VARCHAR(255) NOT NULL COMMENT '学习计划标题',
  `summary` VARCHAR(1000) DEFAULT NULL COMMENT '学习计划摘要',
  `base_level` VARCHAR(32) NOT NULL COMMENT '当前基础等级：beginner/intermediate/advanced',
  `goal` VARCHAR(500) NOT NULL COMMENT '学习目标',
  `estimated_weeks` INT UNSIGNED NOT NULL COMMENT '预计学习周数',
  `daily_hours` TINYINT UNSIGNED NOT NULL COMMENT '每日学习时长（小时）',
  `status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' COMMENT '计划状态：ACTIVE/COMPLETED/ARCHIVED',
  `current_phase_no` INT UNSIGNED NOT NULL DEFAULT 1 COMMENT '当前进行中的阶段序号',
  `generated_by` VARCHAR(32) NOT NULL DEFAULT 'AI' COMMENT '生成方式：AI/MANUAL',
  `started_at` DATETIME DEFAULT NULL COMMENT '计划开始时间',
  `ended_at` DATETIME DEFAULT NULL COMMENT '计划结束时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0未删除，1已删除',
  PRIMARY KEY (`id`),
  KEY `idx_study_plan_user_status` (`user_id`, `status`),
  KEY `idx_study_plan_user_created_at` (`user_id`, `created_at`),
  CONSTRAINT `fk_study_plan_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习计划主表';

CREATE TABLE `study_plan_phase` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '学习计划阶段ID',
  `plan_id` BIGINT UNSIGNED NOT NULL COMMENT '学习计划ID',
  `phase_no` INT UNSIGNED NOT NULL COMMENT '阶段序号',
  `title` VARCHAR(128) NOT NULL COMMENT '阶段标题',
  `description` VARCHAR(500) DEFAULT NULL COMMENT '阶段描述',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_study_plan_phase_plan_phase_no` (`plan_id`, `phase_no`),
  CONSTRAINT `fk_study_plan_phase_plan_id` FOREIGN KEY (`plan_id`) REFERENCES `study_plan` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习计划阶段表';

CREATE TABLE `study_plan_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '学习任务ID',
  `phase_id` BIGINT UNSIGNED NOT NULL COMMENT '学习计划阶段ID',
  `task_no` INT UNSIGNED NOT NULL COMMENT '任务序号',
  `content` VARCHAR(500) NOT NULL COMMENT '任务内容',
  `is_completed` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已完成：0否，1是',
  `completed_at` DATETIME DEFAULT NULL COMMENT '完成时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_study_plan_task_phase_task_no` (`phase_id`, `task_no`),
  KEY `idx_study_plan_task_completed` (`is_completed`),
  CONSTRAINT `fk_study_plan_task_phase_id` FOREIGN KEY (`phase_id`) REFERENCES `study_plan_phase` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习计划任务表';

-- =========================
-- 3. 知识库域
-- =========================
DROP TABLE IF EXISTS `knowledge_topic_tag`;
DROP TABLE IF EXISTS `knowledge_topic`;
DROP TABLE IF EXISTS `knowledge_category`;

CREATE TABLE `knowledge_category` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '知识分类ID',
  `code` VARCHAR(64) NOT NULL COMMENT '分类编码',
  `name` VARCHAR(64) NOT NULL COMMENT '分类名称',
  `description` VARCHAR(255) DEFAULT NULL COMMENT '分类描述',
  `sort_no` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '排序号',
  `status` VARCHAR(32) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0未删除，1已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_knowledge_category_code` (`code`),
  KEY `idx_knowledge_category_sort_no` (`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识点分类表';

CREATE TABLE `knowledge_topic` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '知识点ID',
  `category_id` BIGINT UNSIGNED NOT NULL COMMENT '知识分类ID',
  `title` VARCHAR(128) NOT NULL COMMENT '知识点标题',
  `summary` VARCHAR(500) DEFAULT NULL COMMENT '知识点摘要',
  `content_markdown` LONGTEXT NOT NULL COMMENT 'Markdown正文内容',
  `difficulty` VARCHAR(32) DEFAULT NULL COMMENT '难度等级：easy/medium/hard',
  `source_type` VARCHAR(32) NOT NULL DEFAULT 'MANUAL' COMMENT '来源类型：MANUAL/AI/IMPORT',
  `estimated_minutes` INT UNSIGNED DEFAULT NULL COMMENT '预计学习时长（分钟）',
  `view_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '查看次数',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0未删除，1已删除',
  PRIMARY KEY (`id`),
  KEY `idx_knowledge_topic_category_id` (`category_id`),
  KEY `idx_knowledge_topic_difficulty` (`difficulty`),
  KEY `idx_knowledge_topic_created_at` (`created_at`),
  CONSTRAINT `fk_knowledge_topic_category_id` FOREIGN KEY (`category_id`) REFERENCES `knowledge_category` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识点主表';

CREATE TABLE `knowledge_topic_tag` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '知识点标签ID',
  `topic_id` BIGINT UNSIGNED NOT NULL COMMENT '知识点ID',
  `tag_name` VARCHAR(64) NOT NULL COMMENT '标签名称',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_knowledge_topic_tag_topic_tag` (`topic_id`, `tag_name`),
  KEY `idx_knowledge_topic_tag_tag_name` (`tag_name`),
  CONSTRAINT `fk_knowledge_topic_tag_topic_id` FOREIGN KEY (`topic_id`) REFERENCES `knowledge_topic` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识点标签表';

-- =========================
-- 4. 练习题域
-- =========================
DROP TABLE IF EXISTS `exercise_submission`;
DROP TABLE IF EXISTS `exercise_question`;

CREATE TABLE `exercise_question` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '练习题ID',
  `category_code` VARCHAR(64) NOT NULL COMMENT '题目分类编码',
  `difficulty` VARCHAR(32) NOT NULL COMMENT '题目难度：easy/medium/hard',
  `title` VARCHAR(200) NOT NULL COMMENT '题目标题',
  `prompt` LONGTEXT NOT NULL COMMENT '题目内容',
  `hint` TEXT DEFAULT NULL COMMENT '作答提示',
  `reference_answer` LONGTEXT DEFAULT NULL COMMENT '参考答案',
  `analysis` LONGTEXT DEFAULT NULL COMMENT '题目解析',
  `score` INT UNSIGNED NOT NULL DEFAULT 100 COMMENT '题目满分',
  `status` VARCHAR(32) NOT NULL DEFAULT 'ENABLED' COMMENT '题目状态：ENABLED/DISABLED',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0未删除，1已删除',
  PRIMARY KEY (`id`),
  KEY `idx_exercise_question_category_difficulty` (`category_code`, `difficulty`),
  KEY `idx_exercise_question_status` (`status`),
  KEY `idx_exercise_question_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='练习题主表';

CREATE TABLE `exercise_submission` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '练习提交记录ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '提交用户ID',
  `exercise_id` BIGINT UNSIGNED NOT NULL COMMENT '练习题ID',
  `answer_text` LONGTEXT NOT NULL COMMENT '用户答案',
  `score` INT UNSIGNED DEFAULT NULL COMMENT '评分结果',
  `is_correct` TINYINT(1) DEFAULT NULL COMMENT '是否正确：0否，1是',
  `comment_text` TEXT DEFAULT NULL COMMENT '评语',
  `explanation_text` LONGTEXT DEFAULT NULL COMMENT '答案解析',
  `suggestions_json` JSON DEFAULT NULL COMMENT '改进建议JSON数组',
  `submitted_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_exercise_submission_user_time` (`user_id`, `submitted_at` DESC),
  KEY `idx_exercise_submission_exercise_id` (`exercise_id`),
  CONSTRAINT `fk_exercise_submission_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_exercise_submission_exercise_id` FOREIGN KEY (`exercise_id`) REFERENCES `exercise_question` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='练习提交记录表';

-- =========================
-- 5. 错题本域
-- =========================
DROP TABLE IF EXISTS `error_book_item`;

CREATE TABLE `error_book_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '错题本条目ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
  `exercise_id` BIGINT UNSIGNED NOT NULL COMMENT '练习题ID',
  `submission_id` BIGINT UNSIGNED NOT NULL COMMENT '来源提交记录ID',
  `mastered` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已掌握：0否，1是',
  `review_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '复习次数',
  `last_reviewed_at` DATETIME DEFAULT NULL COMMENT '最后复习时间',
  `mastered_at` DATETIME DEFAULT NULL COMMENT '掌握时间',
  `note` TEXT DEFAULT NULL COMMENT '用户备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0未删除，1已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_error_book_item_user_submission` (`user_id`, `submission_id`),
  KEY `idx_error_book_item_user_mastered` (`user_id`, `mastered`),
  KEY `idx_error_book_item_exercise_id` (`exercise_id`),
  CONSTRAINT `fk_error_book_item_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_error_book_item_exercise_id` FOREIGN KEY (`exercise_id`) REFERENCES `exercise_question` (`id`),
  CONSTRAINT `fk_error_book_item_submission_id` FOREIGN KEY (`submission_id`) REFERENCES `exercise_submission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='错题本条目表';

-- =========================
-- 6. 收藏域
-- =========================
DROP TABLE IF EXISTS `user_collection`;

CREATE TABLE `user_collection` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '收藏ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
  `source_type` VARCHAR(32) NOT NULL COMMENT '来源类型：KNOWLEDGE_TOPIC/CHAT_MESSAGE/EXERCISE/OTHER',
  `source_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '来源业务ID',
  `title` VARCHAR(200) NOT NULL COMMENT '收藏标题',
  `description` VARCHAR(500) DEFAULT NULL COMMENT '收藏摘要',
  `content_format` VARCHAR(32) NOT NULL COMMENT '内容格式：markdown/text/code',
  `content` LONGTEXT NOT NULL COMMENT '收藏正文内容',
  `snapshot_json` JSON DEFAULT NULL COMMENT '来源快照JSON，用于保留收藏时原始上下文',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0未删除，1已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_collection_user_source` (`user_id`, `source_type`, `source_id`),
  KEY `idx_user_collection_user_created_at` (`user_id`, `created_at` DESC),
  KEY `idx_user_collection_content_format` (`content_format`),
  CONSTRAINT `fk_user_collection_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户收藏表';

-- =========================
-- 7. 聊天域
-- =========================
DROP TABLE IF EXISTS `chat_message`;
DROP TABLE IF EXISTS `chat_conversation`;

CREATE TABLE `chat_conversation` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '会话ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
  `client_id` VARCHAR(64) DEFAULT NULL COMMENT '前端客户端会话标识',
  `title` VARCHAR(200) DEFAULT NULL COMMENT '会话标题',
  `skill_code` VARCHAR(64) NOT NULL COMMENT '聊天技能编码',
  `last_message_preview` VARCHAR(500) DEFAULT NULL COMMENT '最后一条消息摘要',
  `message_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '消息总数',
  `last_active_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最后活跃时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0未删除，1已删除',
  PRIMARY KEY (`id`),
  KEY `idx_chat_conversation_user_active` (`user_id`, `last_active_at` DESC),
  KEY `idx_chat_conversation_client_id` (`client_id`),
  CONSTRAINT `fk_chat_conversation_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='聊天会话表';

CREATE TABLE `chat_message` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '消息ID',
  `conversation_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话ID',
  `role` VARCHAR(32) NOT NULL COMMENT '消息角色：user/assistant/system',
  `content` LONGTEXT NOT NULL COMMENT '消息内容',
  `content_format` VARCHAR(32) NOT NULL DEFAULT 'text' COMMENT '内容格式：text/markdown/code/json',
  `seq_no` INT UNSIGNED NOT NULL COMMENT '会话内消息序号',
  `status` VARCHAR(32) NOT NULL DEFAULT 'COMPLETED' COMMENT '消息状态：PENDING/STREAMING/COMPLETED/FAILED',
  `skill_code` VARCHAR(64) DEFAULT NULL COMMENT '消息使用的技能编码',
  `prompt_tokens` INT UNSIGNED DEFAULT NULL COMMENT '提示词Token数',
  `completion_tokens` INT UNSIGNED DEFAULT NULL COMMENT '输出Token数',
  `total_tokens` INT UNSIGNED DEFAULT NULL COMMENT '总Token数',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chat_message_conversation_seq` (`conversation_id`, `seq_no`),
  KEY `idx_chat_message_conversation_created_at` (`conversation_id`, `created_at`),
  KEY `idx_chat_message_role` (`role`),
  CONSTRAINT `fk_chat_message_conversation_id` FOREIGN KEY (`conversation_id`) REFERENCES `chat_conversation` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='聊天消息表';

-- =========================
-- 8. 学习轨迹域
-- =========================
DROP TABLE IF EXISTS `study_activity_log`;

CREATE TABLE `study_activity_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '学习活动日志ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
  `activity_type` VARCHAR(32) NOT NULL COMMENT '活动类型：PLAN/KNOWLEDGE/EXERCISE/ERROR_BOOK/COLLECTION/CHAT',
  `ref_type` VARCHAR(32) NOT NULL COMMENT '关联对象类型',
  `ref_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联对象ID',
  `title` VARCHAR(200) NOT NULL COMMENT '活动标题',
  `description` VARCHAR(500) DEFAULT NULL COMMENT '活动描述',
  `duration_minutes` INT UNSIGNED DEFAULT NULL COMMENT '耗时（分钟）',
  `occurred_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_study_activity_log_user_occurred_at` (`user_id`, `occurred_at` DESC),
  KEY `idx_study_activity_log_ref` (`ref_type`, `ref_id`),
  KEY `idx_study_activity_log_activity_type` (`activity_type`),
  CONSTRAINT `fk_study_activity_log_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习活动日志表';

-- =========================
-- 9. 多 Agent 运行追踪域
-- =========================
DROP TABLE IF EXISTS `agent_step`;
DROP TABLE IF EXISTS `agent_run`;

CREATE TABLE `agent_run` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `run_id` VARCHAR(64) NOT NULL COMMENT '全局运行ID（与SSE事件runId一致）',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
  `conversation_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '关联会话ID（非对话工作流可为空）',
  `workflow` VARCHAR(32) NOT NULL COMMENT '工作流类型：CHAT/STUDY_PLAN/EXERCISE_GRADING',
  `status` VARCHAR(32) NOT NULL DEFAULT 'RUNNING' COMMENT '状态：RUNNING/COMPLETED/FAILED/CANCELLED',
  `input_summary` VARCHAR(500) DEFAULT NULL COMMENT '输入摘要',
  `output_summary` VARCHAR(500) DEFAULT NULL COMMENT '输出摘要',
  `prompt_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '总输入Token数',
  `completion_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '总输出Token数',
  `total_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '总Token数',
  `latency_ms` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '总耗时（毫秒）',
  `error_message` VARCHAR(500) DEFAULT NULL COMMENT '失败原因',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '开始时间',
  `finished_at` DATETIME DEFAULT NULL COMMENT '结束时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_run_run_id` (`run_id`),
  KEY `idx_agent_run_user_created` (`user_id`, `created_at` DESC),
  KEY `idx_agent_run_conversation` (`conversation_id`),
  CONSTRAINT `fk_agent_run_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='多Agent运行追踪主表';

CREATE TABLE `agent_step` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `run_id` VARCHAR(64) NOT NULL COMMENT '所属运行ID',
  `seq_no` INT UNSIGNED NOT NULL COMMENT '步骤顺序号（从1开始）',
  `agent` VARCHAR(32) NOT NULL COMMENT 'Agent角色编码：router/tutor/coder/reviewer/planner/examiner/profiler',
  `agent_name` VARCHAR(64) DEFAULT NULL COMMENT 'Agent中文展示名',
  `step_type` VARCHAR(32) NOT NULL DEFAULT 'LLM' COMMENT '步骤类型：LLM/TOOL/GRAPH_NODE/SANDBOX/REVIEW',
  `provider` VARCHAR(64) DEFAULT NULL COMMENT '实际命中的模型厂商',
  `model` VARCHAR(64) DEFAULT NULL COMMENT '实际命中的模型名称',
  `fallback_used` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否触发模型降级回退：0否，1是',
  `status` VARCHAR(32) NOT NULL DEFAULT 'COMPLETED' COMMENT '状态：RUNNING/COMPLETED/FAILED/CANCELLED',
  `input_summary` VARCHAR(1000) DEFAULT NULL COMMENT '步骤输入摘要',
  `output_summary` VARCHAR(1000) DEFAULT NULL COMMENT '步骤输出摘要',
  `detail_json` JSON DEFAULT NULL COMMENT '扩展结构化元数据',
  `prompt_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输入Token数',
  `completion_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输出Token数',
  `total_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '总Token数',
  `latency_ms` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '步骤耗时（毫秒）',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_agent_step_run_seq` (`run_id`, `seq_no`),
  CONSTRAINT `fk_agent_step_run_id` FOREIGN KEY (`run_id`) REFERENCES `agent_run` (`run_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='多Agent运行步骤明细表';

-- =========================
-- 10. 知识点画像与 RAG 向量切片域
-- =========================
DROP TABLE IF EXISTS `knowledge_chunk`;
DROP TABLE IF EXISTS `learner_mastery`;
DROP TABLE IF EXISTS `knowledge_point`;

CREATE TABLE `knowledge_point` (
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

CREATE TABLE `learner_mastery` (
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

CREATE TABLE `knowledge_chunk` (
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

SET FOREIGN_KEY_CHECKS = 1;
