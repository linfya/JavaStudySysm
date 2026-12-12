-- 为学习计划 AI 生成能力补充持久化字段
-- 如当前数据库已初始化过旧版 `study_plan` 表，请执行本脚本

ALTER TABLE `study_plan`
  ADD COLUMN `title` VARCHAR(255) NOT NULL COMMENT '学习计划标题' AFTER `user_id`,
  ADD COLUMN `summary` VARCHAR(1000) DEFAULT NULL COMMENT '学习计划摘要' AFTER `title`,
  ADD COLUMN `estimated_weeks` INT UNSIGNED NOT NULL DEFAULT 8 COMMENT '预计学习周数' AFTER `goal`;
