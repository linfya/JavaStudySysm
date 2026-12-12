# Java Agent Backend

## 启动前准备

1. 执行 `java/sql/init_core_schema.sql` 与 `java/sql/seed_exercise_module.sql` 初始化数据库。
2. 复制 `src/main/resources/application-local.example.yml` 为 `src/main/resources/application-local.yml`，填入 MySQL、Redis 和 JWT Secret（也可直接通过环境变量注入：`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PASSWORD`、`APP_JWT_SECRET`）。
3. 设置环境变量 `AI_DASHSCOPE_API_KEY`（兼容旧环境变量 `aliQwen-max`）。

## 启动项目

```bash
.\mvn.cmd spring-boot:run
```

默认端口：`8080`
