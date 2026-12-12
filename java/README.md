# Java Agent Backend

## 启动前准备

1. 执行 `java/sql/init_core_schema.sql` 与 `java/sql/seed_exercise_module.sql` 初始化数据库（老库升级请依次补跑 `java/sql/migrate_agent_trace.sql` 与 `java/sql/migrate_rag_and_mastery.sql`）。
2. 复制 `src/main/resources/application-local.example.yml` 为 `src/main/resources/application-local.yml`，填入 MySQL、Redis 和 JWT Secret（也可直接通过环境变量注入：`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PASSWORD`、`APP_JWT_SECRET`）。
3. 设置环境变量 `AI_DASHSCOPE_API_KEY`（兼容旧环境变量 `aliQwen-max`）；如需多厂商协同，可按需配置 `AI_DEEPSEEK_API_KEY`、`AI_ZHIPU_API_KEY`、`AI_MOONSHOT_API_KEY`（未配置时自动降级回退到 DashScope）。

## 新增多 Agent 底座接口

- `POST /api/v1/chat/stream`：结构化 SSE 事件流（`run_start / agent_start / tool_call / tool_result / token / agent_end / run_end`）
- `GET /api/v1/agent/models`：查看多厂商模型状态与各 Agent 角色路由映射
- `GET /api/v1/agent/runs` / `GET /api/v1/agent/runs/{runId}`：运行追踪与步骤回放
- `GET /api/v1/agent/profile`：学习者知识点掌握度画像与遗忘曲线复习推荐
- `GET /api/v1/agent/rag/status` / `POST /api/v1/agent/rag/reindex` / `GET /api/v1/agent/rag/search`：Redis Stack 向量 RAG 管理与语义检索
- `GET /api/v1/agent/sandbox/status` / `POST /api/v1/agent/sandbox/run`：Docker Java 代码安全沙箱状态与试跑接口

## 启动项目

```bash
.\mvn.cmd spring-boot:run
```

默认端口：`8080`
