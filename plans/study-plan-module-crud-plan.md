# 学习计划模块 CRUD 实施方案

## 1. 目标范围

本次实现覆盖前后端“学习计划”模块完整主流程，围绕已有表 [`study_plan`](java/sql/init_core_schema.sql)、[`study_plan_phase`](java/sql/init_core_schema.sql)、[`study_plan_task`](java/sql/init_core_schema.sql) 完成：

- 获取当前有效学习计划
- 生成新的学习计划
- 查看学习计划详情
- 更新当前阶段进度
- 更新任务完成状态
- 前端页面完成查询、生成、查看、勾选任务、阶段同步

## 2. 后端设计

### 2.1 新增后端文件

建议新增以下学习计划域代码：

- [`StudyPlanController`](java/src/main/java/com/javastudysysm/agent/controller/StudyPlanController.java)
- [`StudyPlanService`](java/src/main/java/com/javastudysysm/agent/service/StudyPlanService.java)
- [`StudyPlanServiceImpl`](java/src/main/java/com/javastudysysm/agent/service/impl/StudyPlanServiceImpl.java)
- [`StudyPlanEntity`](java/src/main/java/com/javastudysysm/agent/entity/StudyPlanEntity.java)
- [`StudyPlanPhaseEntity`](java/src/main/java/com/javastudysysm/agent/entity/StudyPlanPhaseEntity.java)
- [`StudyPlanTaskEntity`](java/src/main/java/com/javastudysysm/agent/entity/StudyPlanTaskEntity.java)
- [`StudyPlanMapper`](java/src/main/java/com/javastudysysm/agent/mapper/StudyPlanMapper.java)
- [`StudyPlanPhaseMapper`](java/src/main/java/com/javastudysysm/agent/mapper/StudyPlanPhaseMapper.java)
- [`StudyPlanTaskMapper`](java/src/main/java/com/javastudysysm/agent/mapper/StudyPlanTaskMapper.java)
- [`StudyPlanGenerateRequest`](java/src/main/java/com/javastudysysm/agent/dto/study/StudyPlanGenerateRequest.java)
- [`StudyPlanSummaryResponse`](java/src/main/java/com/javastudysysm/agent/dto/study/StudyPlanSummaryResponse.java)
- [`StudyPlanDetailResponse`](java/src/main/java/com/javastudysysm/agent/dto/study/StudyPlanDetailResponse.java)
- [`StudyPlanPhaseResponse`](java/src/main/java/com/javastudysysm/agent/dto/study/StudyPlanPhaseResponse.java)
- [`StudyPlanTaskResponse`](java/src/main/java/com/javastudysysm/agent/dto/study/StudyPlanTaskResponse.java)
- [`StudyPlanPhaseProgressUpdateRequest`](java/src/main/java/com/javastudysysm/agent/dto/study/StudyPlanPhaseProgressUpdateRequest.java)
- [`StudyPlanTaskStatusUpdateRequest`](java/src/main/java/com/javastudysysm/agent/dto/study/StudyPlanTaskStatusUpdateRequest.java)

### 2.2 接口设计

复用现有鉴权模式 [`AuthService.getCurrentSession()`](java/src/main/java/com/javastudysysm/agent/service/AuthService.java:19) 和统一返回体 [`ApiResponse.success()`](java/src/main/java/com/javastudysysm/agent/dto/common/ApiResponse.java:29)。接口统一挂在 `/api/v1/study/plans`。

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/api/v1/study/plans/current` | 获取当前有效计划摘要，供当前前端页面首屏使用 |
| POST | `/api/v1/study/plans/generate` | 生成新计划并返回详情 |
| GET | `/api/v1/study/plans/{planId}` | 查看指定计划详情 |
| PATCH | `/api/v1/study/plans/{planId}/phase` | 更新当前阶段序号 |
| PATCH | `/api/v1/study/plans/{planId}/tasks/{taskId}` | 更新任务完成状态 |

### 2.3 实体映射建议

参考 [`ConversationEntity`](java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java:16) 的 MyBatis Plus 风格：

- [`StudyPlanEntity`](java/src/main/java/com/javastudysysm/agent/entity/StudyPlanEntity.java)
  - `id`
  - `userId`
  - `baseLevel`
  - `goal`
  - `dailyHours`
  - `status`
  - `currentPhaseNo`
  - `generatedBy`
  - `startedAt`
  - `endedAt`
  - `deleted`
  - `createdAt`
  - `updatedAt`
- [`StudyPlanPhaseEntity`](java/src/main/java/com/javastudysysm/agent/entity/StudyPlanPhaseEntity.java)
  - `id`
  - `planId`
  - `phaseNo`
  - `title`
  - `description`
  - `createdAt`
  - `updatedAt`
- [`StudyPlanTaskEntity`](java/src/main/java/com/javastudysysm/agent/entity/StudyPlanTaskEntity.java)
  - `id`
  - `phaseId`
  - `taskNo`
  - `content`
  - `isCompleted`
  - `completedAt`
  - `createdAt`
  - `updatedAt`

其中 [`StudyPlanEntity`](java/src/main/java/com/javastudysysm/agent/entity/StudyPlanEntity.java) 建议增加逻辑删除字段，风格与 [`ConversationEntity.deleted`](java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java:35) 保持一致。

## 3. 生成计划的数据流

### 3.1 输入校验

[`StudyPlanGenerateRequest`](java/src/main/java/com/javastudysysm/agent/dto/study/StudyPlanGenerateRequest.java) 建议包含：

- `baseLevel` 必填
- `goal` 必填，去首尾空格后不能为空，长度建议限制 500
- `dailyHours` 必填，兼容前端当前字符串值：
  - `1-2 小时`
  - `2-4 小时`
  - `4小时以上`

### 3.2 每日时长映射

前端当前传入的是标签值 [`dailyHours`](web/src/lib/api.ts:93)，数据库字段是数值型 [`study_plan.daily_hours`](java/sql/init_core_schema.sql:61)。后端服务中增加固定映射：

- `1-2 小时` -> `2`
- `2-4 小时` -> `4`
- `4小时以上` -> `6`

同时保留一个反向格式化方法供响应使用：

- `<= 2` -> `1-2 小时`
- `<= 4` -> `2-4 小时`
- `> 4` -> `4小时以上`

### 3.3 生成规则

不依赖额外 AI 接口时，先采用稳定的规则生成，确保接口可用：

1. 根据 `baseLevel` 与 `goal` 推导计划标题
2. 根据每日时长推导总周数
3. 默认生成 3 个阶段
4. 每个阶段生成 3 到 4 条任务
5. 摘要中体现学习目标、基础水平、每日投入

建议规则如下：

- 零基础：总周期偏长，先补语法、面向对象、框架入门
- 了解基本语法：先巩固集合、多线程、JVM、数据库
- 熟悉面向对象：加强 Spring Boot、工程化、接口设计
- 有项目经验：偏实战项目、源码理解、性能优化

### 3.4 旧计划处理策略

生成新计划前，查询当前用户 `ACTIVE` 且未删除计划：

- 将旧计划状态改为 `ARCHIVED`
- 保留历史记录，不直接物理删除
- 新计划插入后成为唯一当前 `ACTIVE` 计划

这样既兼容 [`getCurrentPlan()`](web/src/lib/api.ts:439) 的单计划读取，也保留未来历史计划页扩展空间。

## 4. 查询接口设计

### 4.1 当前计划接口

[`GET /api/v1/study/plans/current`](java/src/main/java/com/javastudysysm/agent/controller/StudyPlanController.java) 返回前端首屏所需摘要结构，兼容 [`StudyPlan`](web/src/lib/api.ts:78) 的现有使用，同时建议扩展为统一详情结构的精简版。

建议返回字段：

- `id`
- `title`
- `summary`
- `estimatedWeeks`
- `dailyHoursLabel`
- `baseLevel`
- `goal`
- `generatedAt`
- `status`
- `currentPhaseNo`
- `phases`

### 4.2 详情接口

[`GET /api/v1/study/plans/{planId}`](java/src/main/java/com/javastudysysm/agent/controller/StudyPlanController.java) 返回完整详情，供前端点击刷新或后续详情页使用。

建议 `phases` 结构从当前字符串任务数组升级为对象数组：

- phase
  - `id`
  - `phaseNo`
  - `weekLabel`
  - `title`
  - `description`
  - `isCurrent`
  - `isCompleted`
  - `tasks`
- task
  - `id`
  - `taskNo`
  - `content`
  - `completed`
  - `completedAt`

### 4.3 字段映射

当前前端 [`StudyPlanPhase.tasks`](web/src/lib/api.ts:75) 仅为字符串数组，不足以支撑任务勾选更新。实现时应升级 [`StudyPlan`](web/src/lib/api.ts:78) 相关类型，避免页面只能展示不能操作。

## 5. 更新接口设计

### 5.1 更新当前阶段

[`PATCH /api/v1/study/plans/{planId}/phase`](java/src/main/java/com/javastudysysm/agent/controller/StudyPlanController.java)

请求体建议：

```json
{
  "currentPhaseNo": 2
}
```

处理规则：

- 校验计划属于当前登录用户
- 校验阶段序号必须在 `1..maxPhaseNo` 之间
- 更新 [`study_plan.current_phase_no`](java/sql/init_core_schema.sql:63)
- 当当前阶段推进到最后阶段且全部任务完成时，可同步将状态改为 `COMPLETED`

### 5.2 更新任务完成状态

[`PATCH /api/v1/study/plans/{planId}/tasks/{taskId}`](java/src/main/java/com/javastudysysm/agent/controller/StudyPlanController.java)

请求体建议：

```json
{
  "completed": true
}
```

处理规则：

- 校验任务归属到对应阶段，阶段归属到对应计划，计划归属当前用户
- `completed = true` 时写入 `completed_at`
- `completed = false` 时清空 `completed_at`
- 每次任务状态变化后重算：
  - 当前阶段是否全部完成
  - 计划是否全部完成
  - 是否需要自动推进 `current_phase_no`

### 5.3 推荐状态流转

- 初始状态：`ACTIVE`
- 所有任务完成：`COMPLETED`
- 新计划覆盖旧计划：旧计划改 `ARCHIVED`

`current_phase_no` 更新建议：

- 手动更新阶段接口优先
- 任务自动推进仅在当前阶段已全部完成且存在下一阶段时，将 `current_phase_no + 1`
- 如果最后阶段全部完成，则状态置为 `COMPLETED`

## 6. 前端改造规划

### 6.1 API 类型扩展

需要修改 [`web/src/lib/api.ts`](web/src/lib/api.ts)：

- 将 [`StudyPlanPhase`](web/src/lib/api.ts:71) 从字符串任务结构升级为任务对象结构
- 新增 `StudyPlanTask`
- 新增 `StudyPlanDetail`
- 新增 `updateStudyPlanPhase()``
- 新增 `updateStudyPlanTaskStatus()``
- 新增 `getStudyPlanDetail()``

建议类型方向：

- `StudyPlanTask`
  - `id`
  - `taskNo`
  - `content`
  - `completed`
  - `completedAt`
- `StudyPlanPhase`
  - `id`
  - `phaseNo`
  - `weekLabel`
  - `title`
  - `description`
  - `isCurrent`
  - `isCompleted`
  - `tasks: StudyPlanTask[]`

### 6.2 页面交互改造

需要修改 [`web/src/pages/study/Plan.tsx`](web/src/pages/study/Plan.tsx)：

- 保留现有首次加载当前计划逻辑
- 生成成功后使用返回详情直接刷新视图
- 为阶段卡片增加“设为当前阶段”操作
- 为任务列表增加复选勾选交互
- 任务状态更新后本地刷新或重新拉取详情
- 展示当前阶段、高亮已完成阶段、展示任务完成状态

建议交互：

- 当前阶段卡片显示 `进行中`
- 已完成阶段显示 `已完成`
- 任务勾选后立即禁用按钮直至接口返回
- 接口失败时通过 [`getErrorMessage()`](web/src/lib/api.ts:395) 回显错误

### 6.3 页面数据流

```mermaid
flowchart TD
    A[进入学习计划页] --> B[调用 current 接口]
    B --> C{是否存在当前计划}
    C -->|否| D[展示生成表单]
    C -->|是| E[渲染计划与阶段任务]
    D --> F[提交 generate 接口]
    F --> E
    E --> G[勾选任务]
    G --> H[调用 task 更新接口]
    H --> E
    E --> I[切换当前阶段]
    I --> J[调用 phase 更新接口]
    J --> E
```

## 7. 联调验证清单

### 7.1 后端验证

- 未登录访问学习计划接口应被 [`SecurityConfig`](java/src/main/java/com/javastudysysm/agent/config/SecurityConfig.java:26) 拦截
- 非本人计划或任务访问应返回业务异常
- 无当前计划时 [`getCurrentPlan()`](web/src/lib/api.ts:439) 返回 `null`
- 生成计划后应自动归档旧计划
- 勾选任务后数据库 `is_completed` 与 `completed_at` 正确变化
- 全部任务完成后计划状态自动变更为 `COMPLETED`

### 7.2 前端验证

- 首次进入无计划时显示空态
- 生成计划后页面展示完整阶段与任务
- 刷新页面后可再次正确读取当前计划
- 勾选任务后状态即时回显
- 阶段切换后高亮随之更新
- 接口异常时页面错误提示正常

## 8. 推荐实施顺序

1. 建立学习计划 Entity 与 Mapper
2. 建立 DTO 与统一响应结构
3. 实现 [`StudyPlanService`](java/src/main/java/com/javastudysysm/agent/service/StudyPlanService.java) 查询与生成逻辑
4. 实现任务状态与阶段推进逻辑
5. 增加 [`StudyPlanController`](java/src/main/java/com/javastudysysm/agent/controller/StudyPlanController.java)
6. 扩展 [`web/src/lib/api.ts`](web/src/lib/api.ts)
7. 改造 [`web/src/pages/study/Plan.tsx`](web/src/pages/study/Plan.tsx)
8. 进行接口联调与手工验证

## 9. 实施注意点

- 前端路径使用 `/v1/...`，实际会由 [`API_PREFIX`](web/src/lib/api.ts:1) 拼成 `/api/v1/...`
- 学习计划相关接口不需要额外放开匿名访问，应沿用当前登录鉴权
- 为减少实现复杂度，第一版优先使用规则生成计划，后续再接 AI 文本生成
- 若后端返回详情结构，前端当前计划接口与详情接口可共用一套渲染模型
