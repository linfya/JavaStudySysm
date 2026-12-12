# JavaStudySysm — 多 AI 协同编排的 Java 学习智能体

基于 **Spring Boot 3 + Spring AI Alibaba + React 19** 构建的多 AI 协同编排 Java 学习智能体平台，包含智能多 Agent 协同对话（Router 意图路由 + Tutor / Coder ⇄ Reviewer 审查反思闭环 + Planner / Examiner 专家 + 用户隔离工具调用）、多厂商模型路由（通义千问 / DeepSeek / 智谱 / Kimi）、协作时间线与运行回放可视化、学习计划生成、知识库、在线练习与批改、错题本、收藏与学习仪表盘。

## 目录结构

- `java/`：Spring Boot 3.5 + JDK 21 后端（MyBatis-Plus、MySQL、Redis、Spring AI Alibaba）
- `web/`：React 19 + TypeScript + Vite + Tailwind CSS 4 前端

## 快速启动

### 1. 初始化数据库

按顺序执行 SQL 脚本：

1. `java/sql/init_core_schema.sql`
2. `java/sql/seed_exercise_module.sql`（练习题示例数据）

### 2. 配置本地敏感信息

复制 `java/src/main/resources/application-local.example.yml` 为 `java/src/main/resources/application-local.yml`（已加入 `.gitignore`），填入 MySQL、Redis、JWT 密钥；并设置环境变量 `AI_DASHSCOPE_API_KEY`（兼容原有 `aliQwen-max`）。

### 3. 启动后端

```bash
cd java
.\mvn.cmd spring-boot:run
```

默认端口：`8080`

### 4. 启动前端

```bash
cd web
npm install
npm run dev
```

默认地址：`http://localhost:3000`（Vite 已配置 `/api` 反向代理到 `http://localhost:8080`）。
