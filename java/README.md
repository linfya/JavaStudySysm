# Java Agent Backend

## 启动前准备

1. 执行 `java/sql/init_mysql.sql` 初始化数据库。
2. 修改 `java/src/main/resources/application.yml` 中的 MySQL 连接信息。
3. 在系统环境变量中设置 `aliQwen-max` 或 `ALI_QWEN_MAX`。

## 启动项目

```bash
mvn spring-boot:run
```

默认端口：`8080`
