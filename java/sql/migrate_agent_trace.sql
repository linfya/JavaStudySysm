USE `java_study_system`;

CREATE TABLE IF NOT EXISTS `agent_run` (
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

CREATE TABLE IF NOT EXISTS `agent_step` (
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
