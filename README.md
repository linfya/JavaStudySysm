# JavaStudySysm — 多 AI 协同编排的 Java 学习智能体

基于 **Spring Boot 3 + Spring AI Alibaba（StateGraph）+ React 19** 构建的多 AI 协同编排 Java 学习辅助平台。

## 核心多 Agent 架构与功能亮点

1. **多厂商模型路由（`ModelRouter`）**：
   - 同时支持 **阿里云通义千问（DashScope）**、**DeepSeek**、**智谱 GLM**、**Moonshot Kimi** 等 OpenAI 兼容厂商；
   - 按 7 个 Agent 角色（`router / tutor / coder / reviewer / planner / examiner / profiler`）独立绑定模型与温度参数，未配置外部厂商 Key 时自动降级回退到通义千问。
2. **多 Agent 对话协同编排（`ChatOrchestrator`）**：
   - **总控路由（Router）**：自动识别 `TUTOR / CODE / PLAN / EXERCISE` 意图并规划协作链路；
   - **代码反思闭环（Coder ⇄ Reviewer）**：代码类任务自动经过独立 Reviewer 质量评分审查，未通过则自动打回 Coder 进行第 2 轮流式修订；
   - **用户隔离业务工具（`ToolContext`）**：Agent 可安全查询当前用户的学习计划、未掌握错题、知识掌握度画像与 RAG 知识库。
3. **Redis Stack 向量 RAG 与学习者画像（`KnowledgeRagService` + `ProfilerAgent`）**：
   - 接入 DashScope `text-embedding-v3` + Redis Stack HNSW 向量索引（无 RediSearch 时平滑降级 MySQL 关键词检索）；
   - 对话结束后由异步 **Profiler Agent** 自动更新 12 维 Java 知识点掌握度并按遗忘曲线规划复习时间，仪表盘以交互雷达图呈现。
4. **Spring AI Alibaba `StateGraph` 固定工作流 + Docker Java 安全沙箱**：
   - **`StudyPlanGraph`**：并行聚合画像 / 错题 / 历史计划 → `Planner` 生成 → 规则校验器条件边自动重试修复；
   - **`GradingGraph`**：Docker 隔离容器（`--network none`、内存/CPU/超时限制）真实编译运行 Java 代码 → `Examiner` 结合实测结果批改 → 未通过自动归入错题本。
5. **全链路可视化**：
   - 对话页右侧实时渲染 **多 Agent 协作时间线**（节点流转、厂商模型、工具调用、Reviewer 评分进度条、历史回放）；
   - 独立 **AI 编排中心（`/agent/studio`）** 一页总览多模型状态、RAG 状态、沙箱状态与全平台运行流水回放。

## 目录结构

- `java/`：Spring Boot 3.5 + JDK 21 后端（MyBatis-Plus、MySQL、Redis Stack、Spring AI Alibaba）
  - Redis 职责分层：Spring Data Redis（Lettuce）用于认证会话与接口限流；Redisson 用于 Spring AI 对话记忆（DB 1）；Jedis 用于 Redis Stack HNSW 向量索引（DB 0）。
- `web/`：React 19 + TypeScript + Vite + Tailwind CSS 4 前端（路由懒加载分包）

## 快速启动

### 1. 初始化数据库

全新部署直接执行：
1. `java/sql/init_core_schema.sql`
2. `java/sql/seed_exercise_module.sql`

若已有旧库，按顺序补跑增量迁移脚本：
1. `java/sql/migrate_agent_trace.sql`
2. `java/sql/migrate_rag_and_mastery.sql`

### 2. 配置本地敏感信息

复制 `java/src/main/resources/application-local.example.yml` 为 `java/src/main/resources/application-local.yml`（已加入 `.gitignore`），填入 MySQL、Redis、JWT Secret 及可选的多厂商 API Key；并设置环境变量 `AI_DASHSCOPE_API_KEY`（兼容原有 `aliQwen-max`）。

### 3. 启动后端与前端

```bash
# 启动后端（端口 8080）
cd java
.\mvn.cmd spring-boot:run

# 启动前端（端口 3000）
cd web
npm install
npm run dev
```
