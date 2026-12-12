# Service 模块超详细学习文档

本文档面向“刚接手项目、Java 和 Spring Boot 基础还不牢”的读者，目标不是只告诉你“这段代码在干什么”，而是尽量把 [`service`](../java/src/main/java/com/javastudysysm/agent/service) 模块相关代码拆到你可以顺着读懂、复述、再自己改的程度。

本阶段重点覆盖以下 4 个文件：

- [`ChatService.java`](../java/src/main/java/com/javastudysysm/agent/service/ChatService.java)
- [`ConversationService.java`](../java/src/main/java/com/javastudysysm/agent/service/ConversationService.java)
- [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)
- [`ConversationServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java)

同时会补充这些“被 service 层调用或依赖”的文件，否则你看 service 时会经常遇到“这个类型到底是什么”的问题：

- [`ChatStreamRequest.java`](../java/src/main/java/com/javastudysysm/agent/dto/chat/ChatStreamRequest.java)
- [`ConversationEntity.java`](../java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java)
- [`ChatMessageEntity.java`](../java/src/main/java/com/javastudysysm/agent/entity/ChatMessageEntity.java)
- [`ConversationMapper.java`](../java/src/main/java/com/javastudysysm/agent/mapper/ConversationMapper.java)
- [`ChatMessageMapper.java`](../java/src/main/java/com/javastudysysm/agent/mapper/ChatMessageMapper.java)
- [`SkillRegistry.java`](../java/src/main/java/com/javastudysysm/agent/skill/SkillRegistry.java)
- [`QwenClient.java`](../java/src/main/java/com/javastudysysm/agent/client/QwenClient.java)
- [`QwenStreamHandler.java`](../java/src/main/java/com/javastudysysm/agent/client/QwenStreamHandler.java)
- [`BusinessException.java`](../java/src/main/java/com/javastudysysm/agent/exception/BusinessException.java)

---

# 1. 先建立整体感觉：service 模块在整个后端里是什么位置

如果把后端想成一家餐厅，可以这样理解：

- controller 层：前台服务员，负责接收用户请求、返回结果
- service 层：后厨主逻辑，负责真正决定“这件事怎么做”
- mapper 层：仓库管理员 / 数据库搬运工，负责把 Java 对象和数据库数据互相转换
- client 层：外部合作方接口调用器，这个项目里主要是调用千问大模型
- entity / dto：数据载体

所以 [`service`](../java/src/main/java/com/javastudysysm/agent/service) 层的核心职责是：

1. 接到 controller 传来的参数
2. 判断要执行什么业务
3. 调用 mapper 查库/写库
4. 调用 client 请求外部 AI 服务
5. 整理结果后返回给 controller
6. 如果流程出错，抛出业务异常

这个项目的 service 目前可以粗分成两组：

## 1.1 聊天服务
由 [`ChatService`](../java/src/main/java/com/javastudysysm/agent/service/ChatService.java) 和 [`ChatServiceImpl`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 负责。

它做的事包括：

- 接收用户的一条提问
- 判断是不是新会话
- 保存用户消息
- 创建 assistant 消息占位
- 调用千问流式生成答案
- 一边生成一边通过 SSE 推送给前端
- 完成后更新数据库中的消息与会话状态

## 1.2 会话服务
由 [`ConversationService`](../java/src/main/java/com/javastudysysm/agent/service/ConversationService.java) 和 [`ConversationServiceImpl`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java) 负责。

它做的事包括：

- 查询某个前端客户端对应的历史会话列表
- 查询某个会话的详细消息记录
- 删除某个会话

---

# 2. 文件一：[`ChatService.java`](../java/src/main/java/com/javastudysysm/agent/service/ChatService.java) 逐项解释

源码非常短：

```java
public interface ChatService {
    SseEmitter streamChat(ChatStreamRequest request);
}
```

## 2.1 这是一个什么文件
[`ChatService`](../java/src/main/java/com/javastudysysm/agent/service/ChatService.java) 是一个 **接口**，不是具体实现类。

接口的意思是：

- 先定义“应该提供哪些能力”
- 暂时不写“具体怎么做”
- 具体做法交给实现类完成

在这里，真正实现它的是 [`ChatServiceImpl`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)。

## 2.2 为什么要先写接口
这样做通常有几个目的：

1. 分层更清晰
2. controller 不需要关心底层实现细节
3. 以后如果要换实现类，改动范围更小
4. 单元测试时更容易 mock

## 2.3 方法 [`streamChat()`](../java/src/main/java/com/javastudysysm/agent/service/ChatService.java)
这个方法签名非常关键：

- 入参是 [`ChatStreamRequest`](../java/src/main/java/com/javastudysysm/agent/dto/chat/ChatStreamRequest.java)
- 返回值是 `SseEmitter`

### 2.3.1 入参 [`ChatStreamRequest`](../java/src/main/java/com/javastudysysm/agent/dto/chat/ChatStreamRequest.java) 是什么
它代表“前端发起一次聊天请求时提交的参数对象”。

里面主要有：

- `conversationId`：会话 ID，可空
- `clientId`：客户端标识，不可空
- `message`：用户问题内容，不可空
- `skillCode`：技能编码，可空

也就是说，一次聊天至少得知道：

- 谁在问：`clientId`
- 问了什么：`message`

### 2.3.2 返回值 `SseEmitter` 是什么
`SseEmitter` 是 Spring MVC 提供的一个类，用来做 **SSE（Server-Sent Events，服务端推送）**。

它的特点是：

- 前端发起一次 HTTP 请求
- 服务器保持连接不断开
- 服务器可以不断往前端推送消息

这非常适合 AI 聊天场景，因为模型生成答案通常是“一个字一个字、一个片段一个片段”出来的，而不是瞬间一次性返回。

所以 [`streamChat()`](../java/src/main/java/com/javastudysysm/agent/service/ChatService.java) 的真实语义不是“立即返回聊天结果”，而是：

> 建立一个持续推送的响应通道，让后端把 AI 的流式输出不断推给前端。

---

# 3. 文件二：[`ConversationService.java`](../java/src/main/java/com/javastudysysm/agent/service/ConversationService.java) 逐项解释

源码内容：

```java
public interface ConversationService {
    List<ConversationSummaryResponse> listConversations(String clientId);
    ConversationDetailResponse getConversationDetail(String clientId, Long conversationId);
    void deleteConversation(String clientId, Long conversationId);
}
```

## 3.1 它的定位
[`ConversationService`](../java/src/main/java/com/javastudysysm/agent/service/ConversationService.java) 是“会话管理服务接口”。

和聊天生成不同，它关注的是“聊天历史数据管理”。

## 3.2 方法一 [`listConversations()`](../java/src/main/java/com/javastudysysm/agent/service/ConversationService.java)
作用：列出某个客户端的所有会话摘要。

这里的“摘要”不是完整消息，而是首页列表常见的简略信息，比如：

- 会话 ID
- 标题
- skillCode
- 最近一条消息预览
- 消息数量
- 最后活跃时间

返回类型是 `List<ConversationSummaryResponse>`，即“多个会话摘要对象”。

## 3.3 方法二 [`getConversationDetail()`](../java/src/main/java/com/javastudysysm/agent/service/ConversationService.java)
作用：根据 `clientId + conversationId` 查询一个会话的完整详情。

这里为什么同时要 `clientId` 和 `conversationId`？

因为不能只靠会话 ID 查询。否则只要知道 ID，别人就能看你的会话。这里多加一个 `clientId` 作为访问范围限制，相当于一种轻量级“归属校验”。

## 3.4 方法三 [`deleteConversation()`](../java/src/main/java/com/javastudysysm/agent/service/ConversationService.java)
作用：删除某个客户端拥有的某个会话。

这里返回 `void`，表示成功时不需要返回实体数据，只要能执行完成即可。

---

# 4. 先认识几个 service 层会频繁用到的基础对象

如果你直接看 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)，会遇到大量外部类型。先把最关键的几个基础对象讲清楚。

## 4.1 [`ChatStreamRequest.java`](../java/src/main/java/com/javastudysysm/agent/dto/chat/ChatStreamRequest.java)
这是聊天请求 DTO。

DTO 全称 Data Transfer Object，意思是“专门用于传输数据的对象”。

它的字段：

### `conversationId`
- 类型：`Long`
- 含义：会话 ID
- 用途：
  - 第一次聊天时可以为空，表示新建会话
  - 继续追问时传旧会话 ID，表示往同一个会话追加消息

### `clientId`
- 类型：`String`
- 注解：`@NotBlank`
- 含义：前端生成的客户端唯一标识

`@NotBlank` 是参数校验注解，表示这个字符串：

- 不能为 `null`
- 不能是空字符串
- 不能是全空格

### `message`
- 类型：`String`
- 注解：`@NotBlank`
- 含义：用户本次发送的问题

### `skillCode`
- 类型：`String`
- 含义：指定使用哪个 AI 技能
- 可空：如果不传，后端会尝试自动推断或使用默认技能

## 4.2 [`ConversationEntity.java`](../java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java)
这是会话表对应的实体类。

Entity 一般表示“和数据库表一一对应的数据对象”。

### 注解 [`@TableName("conversation")`](../java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java)
表示这个类对应数据库里的 `conversation` 表。

### 字段逐个解释

#### `id`
主键，数据库自增。

#### `clientId`
属于哪个客户端。

#### `title`
会话标题，通常用用户首条问题截取生成。

#### `skillCode`
当前会话主要使用的技能编码。

#### `lastMessagePreview`
最近一条消息的预览文本。

#### `messageCount`
消息数。

#### `deleted`
逻辑删除标记。

上面有 `@TableLogic`，表示不是物理删掉数据库记录，而是把它标记为已删除。

#### `createdAt`
创建时间。

`@TableField(fill = FieldFill.INSERT)` 表示插入时自动填充。

#### `updatedAt`
更新时间。

`@TableField(fill = FieldFill.INSERT_UPDATE)` 表示插入和更新时都会自动填充。

#### `lastActiveAt`
最后活跃时间，用于列表排序。

## 4.3 [`ChatMessageEntity.java`](../java/src/main/java/com/javastudysysm/agent/entity/ChatMessageEntity.java)
对应 `chat_message` 表。

### 字段逐个解释

#### `id`
消息主键。

#### `conversationId`
这条消息属于哪个会话。

#### `role`
消息角色，常见值：

- `user`
- `assistant`

#### `content`
消息具体内容。

#### `seqNo`
消息在会话中的顺序号。

#### `status`
消息状态，例如：

- `STREAMING`：正在生成
- `DONE`：已完成
- `FAILED`：失败

#### `skillCode`
这条消息使用的技能。

#### `createdAt`
创建时间。

## 4.4 [`BusinessException.java`](../java/src/main/java/com/javastudysysm/agent/exception/BusinessException.java)
这是自定义运行时异常。

它的作用非常简单但很重要：

- 发现业务不满足条件
- 或数据库操作结果不符合预期
- 或 SSE 推送失败
- 就抛出它

然后统一交给全局异常处理器去包装成前端可识别的错误响应。

---

# 5. 文件三：[`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 超详细拆解

这一部分是整份文档最重要的部分。

如果说整个 service 模块里只有一个文件你必须啃下来，那就是 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)。

因为它几乎串起了：

- 会话创建
- 消息创建
- 历史消息拼装
- AI 调用
- SSE 推送
- 生成完成后的状态收尾
- 失败场景处理

你可以把它理解成：

> 这个后端聊天功能真正转起来的核心发动机。

## 5.1 类级别注解与类定义

```java
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService
```

### 5.1.1 [`@Service`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)
表示这是一个 Spring 的 service 组件。

作用：

- 被 Spring 扫描并注册到容器
- 其他类可以自动注入它
- 它承担业务逻辑职责

### 5.1.2 [`@RequiredArgsConstructor`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)
这是 Lombok 注解。

作用：自动为所有 `final` 字段生成构造方法。

也就是说，下面这些字段：

- `conversationMapper`
- `chatMessageMapper`
- `skillRegistry`
- `qwenClient`
- `chatExecutorService`
- `appProperties`

会自动生成一个构造器，然后 Spring 用这个构造器完成依赖注入。

这比手写一长串构造器更简洁。

### 5.1.3 `implements ChatService`
表示它是 [`ChatService`](../java/src/main/java/com/javastudysysm/agent/service/ChatService.java) 接口的具体实现。

---

## 5.2 常量字段解释

### `private static final long SSE_TIMEOUT = 0L;`
这是 SSE 超时时间。

`0L` 在这里通常表示“不主动超时”或交给底层默认策略理解为无限等待。

这样做的原因是：

- AI 生成回答可能持续一段时间
- 如果超时时间太短，前端连接会提前断开

---

## 5.3 成员依赖逐个解释

### `conversationMapper`
类型：[`ConversationMapper`](../java/src/main/java/com/javastudysysm/agent/mapper/ConversationMapper.java)

作用：操作会话表。

会被用来：

- 插入新会话
- 查询会话
- 更新会话

### `chatMessageMapper`
类型：[`ChatMessageMapper`](../java/src/main/java/com/javastudysysm/agent/mapper/ChatMessageMapper.java)

作用：操作消息表。

会被用来：

- 插入用户消息
- 插入 assistant 占位消息
- 更新 assistant 最终内容
- 查询历史消息

### `skillRegistry`
类型：[`SkillRegistry`](../java/src/main/java/com/javastudysysm/agent/skill/SkillRegistry.java)

作用：根据 `skillCode` 或消息内容，决定这次聊天使用哪个技能模板。

### `qwenClient`
类型：[`QwenClient`](../java/src/main/java/com/javastudysysm/agent/client/QwenClient.java)

作用：真正向千问模型发 HTTP 请求，并接收流式响应。

### `chatExecutorService`
类型：`ExecutorService`

作用：把聊天处理逻辑放到线程池异步执行，避免阻塞当前请求线程。

### `appProperties`
类型：`AppProperties`

作用：读取配置项。

在这里主要用来拿：

- 默认技能
- 最大历史消息数量
- 千问配置

---

## 5.4 方法一 [`streamChat()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)

```java
@Override
public SseEmitter streamChat(ChatStreamRequest request) {
    SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
    chatExecutorService.submit(() -> handleStream(request, emitter));
    return emitter;
}
```

这是对外暴露的主入口方法。

### 5.4.1 第一步：创建 `SseEmitter`
这一步建立一个 SSE 推送通道。

你可以把它想成：

- HTTP 连接已经建立
- 但响应还不立即结束
- 服务端后面可以持续往里面塞数据

### 5.4.2 第二步：异步提交任务
`chatExecutorService.submit(...)` 表示把真正的处理逻辑扔到线程池中异步执行。

为什么不直接在这里执行？

因为：

- AI 流式响应可能持续几秒甚至更久
- 如果占着 Web 请求线程不放，吞吐会下降
- 用线程池能更灵活地管理并发任务

### 5.4.3 第三步：立即返回 `emitter`
这一步非常关键。

controller 收到这个 `emitter` 后，就可以把它作为响应体返回给前端。之后真正的数据会在后台线程里不断推送。

所以这个方法不是“把答案算完再返回”，而是“先把推送管道交出去，再慢慢推答案”。

---

## 5.5 方法二 [`handleStream()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)

这是整个聊天链路的总控方法。

你可以把它理解成“导演”，负责按顺序调度所有子步骤。

### 5.5.1 总体流程图

```mermaid
flowchart TD
A[收到聊天请求] --> B[解析 skill]
B --> C[准备会话]
C --> D[发送 conversation 事件]
D --> E[保存 user 消息]
E --> F[创建 assistant 占位消息]
F --> G[发送 assistant_message 事件]
G --> H[组装历史消息]
H --> I[调用千问流式接口]
I --> J[持续收到 delta]
J --> K[不断 SSE 推送]
K --> L[完成后更新数据库]
L --> M[发送 done 事件]
M --> N[结束 emitter]
```

### 5.5.2 第一步：解析技能
`SkillDefinition skill = skillRegistry.resolve(request.getSkillCode(), request.getMessage());`

含义：

- 如果前端传了 `skillCode`，优先用它
- 否则尝试根据消息前缀推断
- 还不行就用默认技能
- 找不到则抛异常

也就是说，这一步决定“AI 这次应该以什么角色和提示词来回答”。

### 5.5.3 第二步：准备会话
`ConversationEntity conversation = prepareConversation(request, skill.code());`

这一步的语义是：

- 如果请求里已有 `conversationId`，就说明是旧会话续聊
- 如果没有 `conversationId`，就创建新会话

### 5.5.4 第三步：发送 `conversation` 事件
这里推送的是 [`ConversationCreatedEvent`](../java/src/main/java/com/javastudysysm/agent/dto/chat/ConversationCreatedEvent.java) 数据。

目的：让前端尽早知道当前会话的：

- `conversationId`
- 标题
- skillCode

这对前端页面很重要，因为它需要知道当前消息属于哪个会话。

### 5.5.5 第四步：创建用户消息与 assistant 占位消息

先创建用户消息：

- 角色：`user`
- 状态：`DONE`
- 内容：用户输入内容

再创建 assistant 消息：

- 角色：`assistant`
- 状态：`STREAMING`
- 内容：空字符串

为什么 assistant 消息先创建一个空壳？

因为前端和数据库都需要尽早拿到一个“即将生成中的消息 ID”。

这样后面每个 `delta` 片段都能明确归属到同一条 assistant 消息。

### 5.5.6 第五步：发送 `assistant_message` 事件
这一步会告诉前端：

- assistant 消息的 ID 是多少
- 所属会话是哪一个
- 角色是 `assistant`

这样前端可以先把一个空白的 AI 消息气泡渲染出来，后面再不断往里面拼接内容。

### 5.5.7 第六步：构建历史消息
`buildHistoryMessages(conversation.getId(), userMessage.getId())`

目的：把这次会话历史上合适的上下文消息组装出来，作为大模型输入的一部分。

注意这里会排除当前用户这条刚插入的消息，避免后面又把当前消息重复追加一次。

### 5.5.8 第七步：调用 [`qwenClient.streamChat()`](../java/src/main/java/com/javastudysysm/agent/client/QwenClient.java)
这一步把以下信息交给千问：

- `systemPrompt`：技能模板
- `history`：历史消息
- `request.getMessage()`：当前用户消息
- `QwenStreamHandler`：回调处理器

这里的回调处理器就是匿名内部类，它定义了 3 个回调：

- `onDelta()`：每收到一小段文本时调用
- `onComplete()`：全部生成完成时调用
- `onError()`：出错时调用

这三个回调是整个“流式聊天体验”的关键。

---

## 5.6 [`onDelta()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 为什么重要

```java
public void onDelta(String delta) {
    fullContent.append(delta);
    send(emitter, "delta", DeltaEvent.builder() ... );
}
```

### 做了两件事

#### 第一件：把增量文本累积到 `fullContent`
因为模型返回的是碎片，所以要边收边拼。

#### 第二件：把当前片段立刻推给前端
事件名是 `delta`。

这就是你在前端看到“AI 像打字机一样一点点输出”的来源。

如果没有这个回调，前端只能等整段答案生成完再一次性看到结果。

---

## 5.7 [`onComplete()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 为什么重要

```java
public void onComplete(String content) {
    String finalContent = fullContent.length() == 0 ? content : fullContent.toString();
    finishConversation(...);
    send(emitter, "done", DoneEvent.builder() ... );
    emitter.complete();
}
```

### 第一步：决定最终内容
正常情况下，最终内容来自 `fullContent`。

这里保留 `content` 参数作为兜底，是为了防止某些情况下增量拼接为空，但底层仍给了完整文本。

### 第二步：调用 [`finishConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)
这是“收尾入库”步骤，主要做：

- 把 assistant 消息状态改成 `DONE`
- 把 assistant 内容写入数据库
- 更新会话最后预览与活跃时间
- 必要时补会话标题

### 第三步：发送 `done` 事件
告诉前端：

- 这次回答已经结束
- 最终完整内容是什么

### 第四步：关闭 SSE 通道
`emitter.complete()` 表示这次推送正常结束。

---

## 5.8 [`onError()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 为什么重要

```java
public void onError(String message) {
    markAssistantFailed(assistantMessage.getId(), message);
    send(emitter, "error", ErrorEvent.builder().message(message).build());
    emitter.complete();
}
```

### 第一件：把 assistant 消息标记为失败
否则数据库里会一直留着一条 `STREAMING` 状态的脏数据。

### 第二件：把错误事件推给前端
前端就可以提示用户“本次生成失败”。

### 第三件：结束连接
因为流程已经失败，没必要继续保持 SSE 连接。

---

## 5.9 外层 `try-catch` 的意义

在 [`handleStream()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 最外层还有一个 `try-catch`。

它负责兜底：

- 不管是解析 skill 报错
- 查库失败
- 插库失败
- SSE 推送失败
- 还是其他未预料异常

都会推一个 `error` 事件，再 `completeWithError(ex)`。

这可以避免线程里直接抛异常后前端什么都收不到。

---

## 5.10 [`prepareConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这个方法有 `@Transactional` 注解。

### `@Transactional` 是什么
表示这个方法运行在事务中。

通俗理解：

- 一组数据库操作要么都成功
- 要么失败时一起回滚

虽然这个方法当前主要是单次插入/单次查询，但加事务通常是为了保持业务动作的一致性，也便于未来扩展。

### 逻辑分两支

#### 分支 A：已有 `conversationId`
说明不是新建会话，而是旧会话继续聊天。

这时调用 [`getAccessibleConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)：

- 校验这个会话存在
- 校验它属于当前 `clientId`
- 校验没被删除

如果不满足，抛出“会话不存在或无权限访问”。

#### 分支 B：没有 `conversationId`
说明需要新建会话。

于是创建 [`ConversationEntity`](../java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java) 并设置字段：

- `clientId`
- `skillCode`
- `title`
- `lastMessagePreview`
- `messageCount = 0`
- `deleted = false`
- `lastActiveAt = now`

插入数据库失败就抛 [`BusinessException`](../java/src/main/java/com/javastudysysm/agent/exception/BusinessException.java)。

### 为什么标题是由 [`buildTitle()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 生成
因为用户第一次发的问题通常就能当会话标题，例如：

“请帮我讲解 HashMap 的底层原理”

标题会截断并压缩空白，避免列表显示过长。

---

## 5.11 [`createMessage()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这是“创建一条聊天消息”的通用方法。

无论是：

- 用户消息
- assistant 消息

都复用这里。

### 第一步：计算下一条顺序号 `nextSeq`
它通过 [`findLatestMessage()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 找到会话中当前最后一条消息。

- 找得到：取其 `seqNo + 1`
- 找不到：说明这是第一条消息，用 `1`

### 第二步：组装实体对象
设置：

- `conversationId`
- `role`
- `content`
- `seqNo`
- `status`
- `skillCode`

### 第三步：插入数据库
插入失败即抛异常。

### 第四步：同步更新会话摘要信息
调用 [`updateConversationAfterMessage()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 更新：

- 消息总数
- 最近消息预览
- 最后活跃时间

### 这里为什么重要
很多初学者会只关注“消息表插入成功了”，但其实聊天列表也需要同步更新，否则首页的会话摘要会不对。

---

## 5.12 [`finishConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这个方法是 AI 回答完成后的正式收尾。

### 第一部分：更新 assistant 消息
先通过 [`requireMessage()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 查到那条占位消息。

然后把它改成：

- `content = assistantContent`
- `status = DONE`
- `skillCode = skillCode`

更新失败抛异常。

### 第二部分：更新会话
再查出会话，并更新：

- `skillCode`
- `lastMessagePreview`
- `lastActiveAt`

如果标题为空，再补一个标题。

### 为什么要等到完成时再更新预览
因为会话列表里通常希望看到的是 AI 最终回答预览，而不是中间碎片。

---

## 5.13 [`markAssistantFailed()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这个方法不是查出实体再更新，而是用 `LambdaUpdateWrapper` 直接构造更新条件。

### 好处

- 不必先查后改
- 代码更短
- 适合这种“按 ID 定向更新几个字段”的场景

### 它更新了什么

- `status = FAILED`
- `content = 错误消息 或 默认‘生成失败’`

这意味着如果 AI 调用失败，数据库里仍然会留下这条 assistant 消息，只不过状态明确是失败。

这样做比“直接删掉失败消息”更有可追踪性。

---

## 5.14 [`buildHistoryMessages()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这是给大模型准备上下文消息的重要方法。

### 第一步：确定最大历史消息数
从配置读取 `maxHistoryMessages`。

如果配置为空，默认用 `20`。

### 第二步：查最近 N 条消息
调用 [`chatMessageMapper.findRecentByConversationId()`](../java/src/main/java/com/javastudysysm/agent/mapper/ChatMessageMapper.java)。

注意 SQL 是按 `seq_no DESC` 查最近几条，也就是倒序拿。

### 第三步：重新按正序排序
因为给大模型喂上下文时，消息顺序必须从早到晚。

所以这里又 `sort(Comparator.comparing(ChatMessageEntity::getSeqNo))`。

### 第四步：过滤无效消息
过滤掉：

- 当前这条用户消息本身
- 非 `DONE` 的 assistant 消息

保留条件：

- 用户消息总是可以保留
- assistant 只有已完成的消息才保留

### 第五步：转换为模型需要的结构
转成 `Map.of("role", ..., "content", ...)`。

这是因为千问接口最终需要的是角色 + 内容列表。

---

## 5.15 [`getAccessibleConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这是一个“访问权限 + 存在性校验”方法。

它查询条件包括：

- `id = conversationId`
- `clientId = 当前客户端`
- `deleted = false`

这代表：

> 只能访问属于自己的、未删除的会话。

如果查不到，抛异常。

这个方法的意义非常大，因为它承担了最基础的一层数据访问保护。

---

## 5.16 [`requireConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这个方法和上一个类似，但不校验 `clientId`。

一般用于内部逻辑流程已经拿到可信的会话 ID 后，只要求：

- 会话存在
- 没被删除

---

## 5.17 [`requireMessage()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

作用很直接：

- 用消息 ID 查询消息
- 查不到就抛异常

这种 `requireXxx` 命名是很常见的风格，意思相当于：

> 我这里必须拿到这个对象，否则整个流程不应该继续。

---

## 5.18 [`findLatestMessage()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

作用：查询某个会话最新的一条消息。

返回值不是 `ChatMessageEntity`，而是 `Optional<ChatMessageEntity>`。

### 为什么用 `Optional`
因为“可能查得到，也可能查不到”。

如果直接返回实体，就要用 `null` 表示不存在；`Optional` 是一种更明确地表达“值可能为空”的写法。

在 [`createMessage()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 中，后面接的是：

- `.map(ChatMessageEntity::getSeqNo)`
- `.orElse(0)`

这表示：

- 有最新消息，就拿它的序号
- 没有，就从 0 开始

---

## 5.19 [`updateConversationAfterMessage()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这个方法每插入一条消息后都会更新会话。

它主要维护会话表中的“摘要信息”：

- `messageCount`
- `lastMessagePreview`
- `lastActiveAt`

这是典型的“冗余字段维护”设计。

### 为什么说是冗余字段
因为严格来说，这些信息都可以实时从消息表算出来。

但是每次都实时统计会比较麻烦且可能更慢，于是项目选择把它们冗余存一份在会话表中，便于会话列表快速展示。

---

## 5.20 [`normalizeRole()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

它把 `ai` 统一改成 `assistant`。

原因是不同系统/历史数据可能对角色命名不一致，而模型接口通常期望固定格式。

所以这个方法是在做“角色标准化”。

---

## 5.21 [`buildTitle()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

作用：根据用户输入生成会话标题。

规则：

1. `text == null` 时标题为“新建对话”
2. 去掉首尾空白
3. 如果为空，标题仍为“新建对话”
4. 把连续空白压缩成一个空格
5. 最长保留 20 个字符

这是典型的“展示字段友好化处理”。

---

## 5.22 [`trimPreview()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

作用：生成预览文本。

规则和标题类似，但长度上限是 100。

这说明：

- 标题更短
- 预览可以更长一些

---

## 5.23 [`send()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 详解

这是一个专门封装 SSE 发送动作的小工具方法。

### 它做了什么
`emitter.send(SseEmitter.event().name(event).data(data));`

即：

- 创建一个 SSE 事件
- 设置事件名
- 放入数据对象
- 推送给前端

### 为什么要封装成单独方法
因为整个类里会多次发送不同事件：

- `conversation`
- `assistant_message`
- `delta`
- `done`
- `error`

如果每次都手写 `emitter.send(...)`，代码会重复。

### 为什么发送失败要抛 [`BusinessException`](../java/src/main/java/com/javastudysysm/agent/exception/BusinessException.java)
因为 SSE 发送失败就意味着当前流式对话已经无法正常继续。

这不是可以忽略的小问题，而是一次业务流程失败。

---

# 6. 文件四：[`ConversationServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java) 超详细拆解

和 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 相比，这个类简单很多，但同样很重要，因为它负责历史会话管理。

## 6.1 类级别注解

- `@Service`：注册为 Spring service 组件
- `@RequiredArgsConstructor`：自动生成包含 `final` 字段的构造器

## 6.2 依赖字段

### `conversationMapper`
用于操作会话表。

### `chatMessageMapper`
用于查询某会话下的消息列表。

---

## 6.3 [`listConversations()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java)

作用：查询某客户端的会话列表。

### 逻辑步骤

1. 构造查询条件：
   - `clientId` 相等
   - `deleted = false`
2. 按 `lastActiveAt` 倒序
3. 执行 `selectList`
4. 把实体对象映射成摘要响应对象

### 为什么要转成 `ConversationSummaryResponse`
因为前端不一定需要数据库实体全部字段。

service 层通常会把数据库实体转换成更适合前端消费的 DTO。

---

## 6.4 [`getConversationDetail()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java)

作用：查询会话详情和完整消息列表。

### 第一步：校验并拿到会话
调用 [`getAccessibleConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java)，确保：

- 会话存在
- 会话属于当前客户端
- 会话未删除

### 第二步：查询该会话全部消息
调用 [`chatMessageMapper.findByConversationIdOrderBySeqNoAsc()`](../java/src/main/java/com/javastudysysm/agent/mapper/ChatMessageMapper.java)。

注意这里按顺序号升序查，保证前端展示时对话顺序正确。

### 第三步：把消息实体转成 [`MessageResponse`](../java/src/main/java/com/javastudysysm/agent/dto/conversation/MessageResponse.java)
复制字段：

- `id`
- `role`
- `content`
- `status`
- `skillCode`
- `seqNo`
- `createdAt`

### 第四步：组装 [`ConversationDetailResponse`](../java/src/main/java/com/javastudysysm/agent/dto/conversation/ConversationDetailResponse.java)
最终返回：

- 会话 ID
- 标题
- skillCode
- 消息列表

---

## 6.5 [`deleteConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java)

作用：删除会话。

### 逻辑步骤

1. 先校验这个会话是否可访问
2. 再调用 `conversationMapper.deleteById(...)`
3. 删除结果不是 1，就抛异常

### 这里的“删除”是逻辑删还是物理删
从 [`ConversationEntity.java`](../java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java) 的 `@TableLogic` 看，这是逻辑删除。

也就是说，看起来调的是 `deleteById`，但 MyBatis-Plus 往往会把它转成“更新 deleted 标记”。

所以数据库记录大概率还在，只是被标记为已删除。

---

## 6.6 [`getAccessibleConversation()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java)

这是内部私有辅助方法。

它的职责和 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 里的同名逻辑很像：

- 做归属校验
- 做未删除校验
- 查不到就抛“会话不存在”

---

## 6.7 [`toSummary()`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java)

作用：把 [`ConversationEntity`](../java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java) 转成 [`ConversationSummaryResponse`](../java/src/main/java/com/javastudysysm/agent/dto/conversation/ConversationSummaryResponse.java)。

这是非常典型的“实体 -> 响应 DTO”转换方法。

这样做好处是：

- controller 不需要自己写转换逻辑
- 返回格式集中管理
- 以后字段调整更方便

---

# 7. service 层依赖对象补充说明

这一节专门解决初学者常见困惑：

> 我不是不懂 service 方法本身，我是不知道它依赖的那些类到底在扮演什么角色。

## 7.1 [`ConversationMapper.java`](../java/src/main/java/com/javastudysysm/agent/mapper/ConversationMapper.java)

它是 MyBatis Mapper 接口。

### 作用
负责把 Java 方法调用映射为 SQL 执行。

### `extends BaseMapper<ConversationEntity>` 是什么意思
表示继承 MyBatis-Plus 提供的通用 CRUD 能力，例如：

- `insert`
- `selectById`
- `selectOne`
- `selectList`
- `updateById`
- `deleteById`

也就是说，你即使不写 SQL，也已经有很多基础数据库操作能直接用。

### 自定义方法
它还写了自己的查询方法，比如：

- `findByClientIdAndDeletedFalseOrderByLastActiveAtDesc`
- `selectByIdAndClientIdAndDeletedFalse`

这些方法通过 `@Select` 直接写 SQL。

## 7.2 [`ChatMessageMapper.java`](../java/src/main/java/com/javastudysysm/agent/mapper/ChatMessageMapper.java)

功能和上面类似，只不过操作的是消息表。

### 重点方法

#### `findByConversationIdOrderBySeqNoAsc`
查会话里的全部消息，按顺序升序。

#### `selectTopByConversationIdOrderBySeqNoDesc`
查最后一条消息。

#### `findRecentByConversationId`
查最近 N 条消息。

这个方法对 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 的上下文拼装非常重要。

## 7.3 [`SkillRegistry.java`](../java/src/main/java/com/javastudysysm/agent/skill/SkillRegistry.java)

它是“技能注册表”。

### 你可以把 skill 理解成什么
可以把 skill 理解成“AI 的回答模式”。

例如：

- `java-tutor`：Java 导师
- `code-generate`：代码生成
- `code-fix`：代码纠错
- `code-optimize`：代码优化

### 它做了什么

1. 在构造器里注册多个技能
2. 从类路径读取对应模板文件内容
3. 对外提供 `resolve(...)` 方法

### 为什么 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 要先调用它
因为发给大模型的 `systemPrompt` 不是固定的，而是根据 skill 不同而不同。

也就是说，同一个聊天接口，实际上可以切换不同“人格 / 任务模式”。

## 7.4 [`QwenClient.java`](../java/src/main/java/com/javastudysysm/agent/client/QwenClient.java)

这是调用千问模型接口的客户端。

### 它的主要职责

1. 组装请求消息列表
2. 拼出 HTTP 请求体
3. 添加认证头
4. 调用远程 `/chat/completions`
5. 解析流式返回
6. 将每个增量片段通过回调抛给上层

### 为什么 service 层不直接写 HTTP 代码
因为分层上更合理：

- service 负责业务编排
- client 负责外部接口调用细节

否则 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 会更臃肿。

## 7.5 [`QwenStreamHandler.java`](../java/src/main/java/com/javastudysysm/agent/client/QwenStreamHandler.java)

它是一个回调接口。

定义了 3 个回调方法：

- `onDelta`
- `onComplete`
- `onError`

你可以把它理解成：

> [`QwenClient.java`](../java/src/main/java/com/javastudysysm/agent/client/QwenClient.java) 一边读流，一边把不同阶段的事件通知给 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)。

这样调用方就能灵活决定：

- 收到片段时做什么
- 结束时做什么
- 出错时做什么

---

# 8. 从一次真实聊天请求的角度，串起来看完整调用链

下面用“用户发送一句话，后端流式返回答案”来串整个 service 模块。

```mermaid
sequenceDiagram
participant Frontend as 前端
participant Controller as Controller
participant ChatService as ChatServiceImpl
participant Skill as SkillRegistry
participant DB as Mapper/DB
participant Qwen as QwenClient

Frontend->>Controller: 发送聊天请求
Controller->>ChatService: streamChat(request)
ChatService->>ChatService: 创建 SseEmitter
ChatService->>ChatService: 异步执行 handleStream
ChatService->>Skill: resolve(skillCode, message)
Skill-->>ChatService: 返回 SkillDefinition
ChatService->>DB: 查询或创建会话
ChatService->>DB: 插入 user 消息
ChatService->>DB: 插入 assistant 占位消息
ChatService-->>Frontend: 推送 conversation 事件
ChatService-->>Frontend: 推送 assistant_message 事件
ChatService->>DB: 查询历史消息
ChatService->>Qwen: 发起流式聊天请求
Qwen-->>ChatService: onDelta(delta)
ChatService-->>Frontend: 推送 delta 事件
Qwen-->>ChatService: onComplete(fullContent)
ChatService->>DB: 更新 assistant 消息与会话状态
ChatService-->>Frontend: 推送 done 事件
```

---

# 9. 小白最容易卡住的几个点

## 9.1 为什么接口和实现类要分开
因为：

- 接口定义能力
- 实现类负责细节

这是典型面向接口编程思路。

## 9.2 为什么消息要先插入一条空的 assistant 记录
因为流式输出还没结束时，数据库和前端都需要一个“正在生成的消息对象”作为承载体。

## 9.3 为什么既要有会话表，又要有消息表
因为它们层级不同：

- 会话表：管理一个对话整体信息
- 消息表：管理对话中的每一条具体消息

## 9.4 为什么会话表里还要存 `lastMessagePreview`、`messageCount`
为了会话列表查询更高效、更方便展示。

## 9.5 为什么要用 SSE
因为 AI 输出是逐步生成的，用 SSE 可以边生成边显示。

## 9.6 为什么很多地方都抛 [`BusinessException`](../java/src/main/java/com/javastudysysm/agent/exception/BusinessException.java)
因为业务代码需要明确告诉上层：

- 当前流程不能正常继续
- 而且这个错误应该用统一方式返回给前端

---

# 10. 对 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 的最终理解总结

如果你读完前面内容，还想用一句最朴素的话理解 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java)，可以记住下面这句：

> 它负责把“用户一次聊天请求”变成一整套完整的后台动作：确认技能、确认会话、保存消息、调用大模型、流式推送给前端、最后把结果写回数据库并收尾。

你也可以把它拆成 6 个动词记忆：

1. 建通道
2. 定技能
3. 准备会话
4. 存消息
5. 拉模型流
6. 收尾更新

---

# 11. 建议你下一步怎么继续学

如果你已经能大致看懂本文档，建议下一步按下面顺序继续：

1. 先看 controller 层，弄懂是谁调用了 [`ChatService.java`](../java/src/main/java/com/javastudysysm/agent/service/ChatService.java) 和 [`ConversationService.java`](../java/src/main/java/com/javastudysysm/agent/service/ConversationService.java)
2. 再看 [`GlobalExceptionHandler.java`](../java/src/main/java/com/javastudysysm/agent/exception/GlobalExceptionHandler.java)，弄懂异常如何统一返回
3. 再看 config 层，理解 `ExecutorService`、`RestTemplate`、配置类怎么注入
4. 最后再回头看前端 SSE 是怎么消费这些事件的

这样学习会比一上来通读全项目更容易建立结构感。

---

# 12. 一句话收尾

对于这个项目来说，[`ConversationServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java) 负责“历史会话管理”，而 [`ChatServiceImpl.java`](../java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java) 负责“聊天主流程调度”；真正把这个后端聊天系统跑起来的核心，是后者。