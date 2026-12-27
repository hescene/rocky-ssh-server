# RockySSH Server

RockySSH 桌面客户端的 Java 服务端，负责用户认证、模型配置、流式对话和远程命令调度。桌面客户端持有 SSH 连接，负责命令审批、终端写入和结果回传。

**在终端 A 发起请求后切换到 B，本轮 `run_command` 仍然只发往 A。** 如果 A 已关闭，调用返回 `session_unavailable`。下一条消息可以在同一聊天中选择 B。

[本地运行](#本地运行) · [客户端接入](#客户端接入) · [终端绑定](#终端绑定) · [接口速查](#接口速查) · [验证与排查](#验证与排查) · [源码导航](#源码导航)

## 本地运行

项目使用 JDK 17、Maven、Spring Boot 3.4.3、Spring AI 1.1.0-M3 和 Google ADK 0.4.0。以下命令在包含根 [pom.xml](pom.xml) 的目录执行。

### 1. 准备依赖

[application.yml](ai-agent-app/src/main/resources/application.yml) 默认启用 `dev`。[application-dev.yml](ai-agent-app/src/main/resources/application-dev.yml) 定义数据源、认证和上传参数，并导入 [ai-agent.yml](ai-agent-app/src/main/resources/agent/ai-agent.yml)。

| 服务 | 开发环境默认值 | 用途 |
| --- | --- | --- |
| MySQL | `127.0.0.1:13306`，库名 `rocky-ssh` | 用户、设备、个人资料及刷新令牌 |
| Redis | `127.0.0.1:16379` | 启动时创建 Redisson 客户端 |
| HTTP / SSE | `http://127.0.0.1:8080/ai-agent/api/v1` | 认证、模型、聊天和文件接口 |
| WebSocket | `ws://127.0.0.1:8080/ws/agent` | 终端注册、心跳、工具调用和结果回传 |

仓库未提供完整的建库建表脚本。首次部署需准备匹配的表结构。登录和用户资料功能涉及 `user`、`user_device`、`user_refresh_token` 和 `user_info`，字段可对照 [MyBatis 映射文件](ai-agent-infrastructure/src/main/resources/mybatis/mapper)。

### 第 24 项会话历史升级

首次部署或从旧版升级时，先在应用使用的 MySQL 库执行 [会话表脚本](docs/sql/24-agent-history.sql)，再启动服务。脚本可重复执行。旧版只存在内存中的历史无法自动补录。

- 同一账号、同一设备标识登录后，查询接口按更新时间倒序返回会话列表，每项包含 `messages`。每个会话内的消息按对话先后排列，包含 `role`（`user` 或 `assistant`）与 `text`。用原 `sessionId` 续聊，模型配置仍需在重启后重新注册。
- 历史只保留用户与助手的可见文本。附件、工具原始参数和结果、隐藏思考、工作目录、终端绑定及自动审批状态不会重放。对话正文可能含有敏感内容，应限制数据库、缓存和备份访问。
- MySQL 保存完整文本快照，Redis 缓存有效期为 30 分钟。缓存未命中或读写失败时使用数据库，应用启动仍依赖既有 Redis 配置。删除时清空正文并保留版本标记，防止迟到的写入恢复已删除记录。
- 验收步骤与限制见 [第 24 项说明](docs/24.Agent会话历史持久化.md)。

### 2. 设置环境变量

在启动进程的环境或 IDE 运行配置中设置这些变量。使用本地开发凭证，避免将真实值写入仓库。示例模板 [ai-agent-example.yml](ai-agent-app/src/main/resources/agent/ai-agent-example.yml) 仅供参考，启动时读取已有的 `ai-agent.yml`。

| 环境变量 | 用途 |
| --- | --- |
| `ROCKY_DB_PASSWORD` | MySQL 密码，默认用户名为 `root` |
| `ROCKY_JWT_SECRET` | HTTP 登录访问令牌的签名密钥，仅服务端使用 |
| `DEEPSEEK_API_KEY` | 默认 Agent 的模型凭证 |
| `BAIDU_AI_SEARCH_API_KEY` | 百度搜索 MCP 的凭证 |
| `ANYSEARCH_API_KEY` | AnySearch MCP 的凭证 |

> [UserAuthConfig](ai-agent-app/src/main/java/cn/syo/config/UserAuthConfig.java) 启动时会以 INFO 级别记录认证配置对象，日志中可能包含 JWT 签名密钥。下方启动命令将这个类的日志级别设为 WARN。使用 IDE 启动时也可添加同一程序参数。

仅运行下面的终端绑定测试时，无需启动这些服务或提供真实密钥。

### 3. 打包并启动

```bash
mvn -pl ai-agent-app -am package -DskipTests
java -jar ai-agent-app/target/ai-agent-app.jar --logging.level.cn.syo.config.UserAuthConfig=WARN
```

也可以在 IDE 运行 [cn.syo.Application](ai-agent-app/src/main/java/cn/syo/Application.java)。启动后，用未携带登录凭证的请求验证 HTTP 端口和认证过滤器。

```bash
curl -i http://127.0.0.1:8080/ai-agent/api/v1/user/info
```

预期返回 `401 Unauthorized`。这一步只验证服务和过滤器可达，完整联调还需要登录、注册模型和连接桌面端。

## 客户端接入

HTTP 接口以 `/ai-agent/api/v1` 为前缀，负责接收对话并返回模型输出。WebSocket 负责把工具调用送到持有 SSH 连接的客户端。两条通道须使用同一登录用户和同一个 `clientId`，服务端据此对应到桌面端。`clientId` 仅允许字母、数字、下划线和连字符，长度 1 至 128。

1. **登录。** 调用 `POST /auth/login`，提交 `username`、`password` 和 `clientId`。从响应的 `data.accessToken` 读取访问令牌，在受保护的 HTTP 请求中携带 `Authorization: Bearer <accessToken>`。
2. **配置并选择模型。** 桌面端通过 `POST /update_client_agent_config` 配置模型服务，再通过 `PUT /client_select_agent_model` 选择模型并注册动态 Runner。确认选择接口返回 `data: true`。默认 `appId` 和 `agentId` 均为 `RockySSHAgent`。
3. **连接工具通道。** 登录后携带访问令牌调用 `POST /ws_ticket?clientId=<设备标识>`，从响应的 `data` 读取票据。票据 30 秒内有效且只能握手一次，重新申请会使同一用户和设备未使用的旧票据失效。随后连接 `/ws/agent?ticket=<票据>`（不带 HTTP 接口前缀），发送 `hello` 和终端列表。收到 `welcome` 后，使用 `session_update` 同步终端变化，并以 `pong` 响应 `ping`。纯文本对话可以不选终端。
4. **发送消息。** 首轮传 `sessionId: null`，后续使用 `start` 返回的聊天 ID。每次发送时重新读取选中的终端标签页 ID，放入 `sessionKey`，并生成唯一的 `turnId`。同一请求重试时保留最初的目标。

> 第 19 项需要同步更新双端。重连须重新申请票据。每轮 stream_chat 请求携带唯一 turnId，客户端仅接受匹配该轮次和终端的命令。同一设备有多条连接时，以较晚签发的票据为准，旧票据迟到的 `hello` 会被拒绝。取消请求后，本轮待审批和排队中的命令不再执行，运行中的命令会收到 Ctrl-C。票据与连接保存在单实例内存中。请在可信环境中联调，避免在日志、截图或检视记录中暴露带令牌的连接地址。

### 流式请求示例

下面示例假设桌面端已为 `desktop-01` 注册模型 `deepseek-flash`，且 `ACCESS_TOKEN` 已保存在当前终端环境中。实际调用时替换为已注册的客户端和模型。示例使用 `sessionKey: null`，可以先验证文本回复。`turnId` 由 `uuidgen` 在每次执行时生成，不要在多次请求间复用。

```bash
curl -N 'http://127.0.0.1:8080/ai-agent/api/v1/stream_chat' \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -H 'Content-Type: application/json' \
  -H 'Accept: text/event-stream' \
  --data '{
    "appId": "RockySSHAgent",
    "agentId": "RockySSHAgent",
    "clientId": "desktop-01",
    "modelId": "deepseek-flash",
    "sessionId": null,
    "sessionKey": null,
    "turnId": "'"$(uuidgen)"'",
    "stream": true,
    "texts": ["请用一句话解释 SSH 的作用，无需执行命令。"],
    "files": []
  }'
```

每个 SSE 事件的 `data:` 后面是一段 JSON。读取 JSON 的 `type` 字段区分事件，成功时通常收到以下序列。

```text
data: {"type":"start","data":{"sessionId":"chat-01"}}

data: {"type":"delta","data":{"author":"RockySSHAgent","content":"SSH 提供加密的远程登录通道。"}}

data: {"type":"done","data":{"finishReason":"stop"}}
```

`delta` 可以出现多次。遇到 `error` 时读取 `data.message` 并结束等待，流初始化失败时可能直接收到 `error`。

## 终端绑定

第 17 项将远程命令绑定到**发送消息时的终端**。一次请求可以包含多次工具调用，这些调用共享本轮的目标。即使聊天 ID 相同，下一轮也可以选择不同终端。

| 标识 | 对应对象 | 在哪里使用 |
| --- | --- | --- |
| `clientId` | 桌面客户端 | 将 HTTP 请求与 WebSocket 连接关联 |
| `sessionId` | ADK 聊天会话 | 多轮对话复用历史 |
| `invocationId` | 本轮 ADK 运行 | 从用户事件中定位本轮终端 |
| `turnId` | 客户端发起的一次流式请求 | 随 `tool_call` 回传，桌面端据此核对本轮的终端、审批策略和取消状态 |
| `sessionKey` | SSH 标签页 | 桌面端据此找到本机 PTY |
| `callId` | 一次工具调用 | 将 `tool_result` 与发出的 `tool_call` 配对 |

```mermaid
sequenceDiagram
    participant C as RockySSH 桌面端
    participant S as 服务端
    participant R as ADK Runner
    participant A as SSH 终端 A
    C->>S: POST stream_chat，sessionKey = A
    S->>R: runAsync，写入本轮用户事件
    Note over C: 用户切换到终端 B
    R->>S: run_command，工具上下文携带 A
    S->>C: WebSocket tool_call，目标 A
    alt A 仍可用且审批允许
        C->>A: 执行命令
        A-->>C: 输出和退出码
        C-->>S: tool_result，携带原 callId
    else A 已关闭
        C-->>S: tool_result，session_unavailable
    end
    S-->>R: 返回工具结果
    S-->>C: SSE 返回模型回复
```

服务端按以下顺序传递目标。

1. [AgentServiceController](ai-agent-trigger/src/main/java/cn/syo/trigger/http/controller/AgentServiceController.java) 读取 `sessionKey`，经 [SshChatServiceAdapter](ai-agent-domain/src/main/java/cn/syo/domain/agent/adapter/SshChatServiceAdapter.java) 传给聊天服务。
2. [ChatService](ai-agent-domain/src/main/java/cn/syo/domain/agent/service/chat/ChatService.java) 将标识放入 ADK 的 `stateDelta`。[WorkspaceBeforeModelCallback](ai-agent-domain/src/main/java/cn/syo/domain/agent/service/workspace/WorkspaceBeforeModelCallback.java) 只读取当前 `invocationId` 对应的用户事件，防止误用其他轮次写入的共享状态。
3. [MySpringAI](ai-agent-domain/src/main/java/cn/syo/domain/agent/service/armory/matter/patch/MySpringAI.java) 将目标写入 Spring AI 的 `ToolContext`。本轮未选终端时清除旧值。
4. [RemoteTerminalToolService](ai-agent-domain/src/main/java/cn/syo/domain/agent/service/armory/matter/mcp/server/RemoteTerminalToolService.java) 在目标缺失时返回 `session_unavailable`。有目标时通过 WebSocket 下发 `tool_call`，由桌面端校验终端、审批并执行。

旧版客户端如果未发送 `sessionKey` 或 `turnId`，仍可进行文本对话，远程命令会返回 `session_unavailable`。联调时应使用支持终端绑定和轮次校验的客户端。

## 接口速查

下表中的 HTTP 路径均相对于 `/ai-agent/api/v1`。除标注的例外外，接口需要登录访问令牌，具体规则见 [UserAuthFilter](ai-agent-trigger/src/main/java/cn/syo/trigger/http/filter/UserAuthFilter.java)。

| 功能 | 方法与路径 | 说明 |
| --- | --- | --- |
| 注册与登录 | `POST /auth/register`、`POST /auth/login`、`POST /auth/refresh_token` | 无需访问令牌 |
| 退出与资料 | `POST /auth/logout`、`GET /user/info`、`POST /user/info` | 退出、查询或修改个人资料 |
| Agent 发现 | `GET /query_all_agent_app_info`、`GET /query_app_agent_info` | 后者传 `agentAppId` |
| 客户端模型 | `POST /update_client_agent_config`、`GET /get_client_agent_models`、`PUT /client_select_agent_model` | 访问令牌可选，提供时会校验 |
| 客户端能力 | `GET /get_client_agent_capabilities`、`POST /update_client_agent_capabilities` | 查询或保存工具、MCP 和 Skill 配置 |
| 工具通道票据 | `POST /ws_ticket` | 需要登录，查询参数传 `clientId`，`data` 为 30 秒一次性票据 |
| 聊天与会话 | `POST /stream_chat`、`POST /query_client_session`、`DELETE /remove_client_session` | 流式聊天需传 `stream: true`，执行远程命令还需传 `sessionKey` 和唯一的 `turnId` |
| 文件与目录 | `POST /upload_file`、`GET /query_directories` | 文件上传使用 `multipart/form-data`，目录查询针对服务端文件系统 |

## 验证与排查

### 运行终端绑定测试

```bash
mvn -pl ai-agent-domain -am test \
  -Dtest=TerminalBindingTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

[TerminalBindingTest](ai-agent-domain/src/test/java/cn/syo/domain/agent/service/workspace/TerminalBindingTest.java) 覆盖不同轮次的事件隔离、空目标拒绝和同一聊天依次选择 A、B、无终端的场景。测试使用真实 ADK Runner 和模拟模型，不连接远程主机。

### 双终端手动验收

在两台便于区分的测试主机上打开 A、B 两个标签页。先分别运行 `hostname`，记录预期结果。确认模型实际触发了 `run_command`，再核对终端回显与工具结果。

| 操作 | 预期结果 |
| --- | --- |
| 在 A 请求执行 `hostname`，模型回复前切换到 B | 命令只写入 A，B 没有该命令的输入 |
| 在同一聊天中从 B 发起下一轮请求 | 本轮使用 B |
| 在工具下发前关闭选中的 A | 返回 `session_unavailable`，不转发到 B |
| 未选中终端时发起文本对话 | 可以正常回答，尝试执行命令时拒绝调用 |

### 常见问题

| 现象 | 检查方法 |
| --- | --- |
| HTTP 返回 `401` | 检查 `Authorization` 中的访问令牌及有效期。旧版共享令牌已停用。 |
| 模型选择返回 `false` 或提示 Runner 未注册 | 核对 `clientId`、`modelId` 和登录状态。更新配置、选择模型和聊天使用同一套身份规则，登录后按用户与 `clientId` 隔离，未登录时使用独立的访客身份。聊天必须登录，未登录时保存的配置不会带入登录后的身份，登录或切换用户后需重新配置并选择模型。 |
| `Session not found` | 核对登录用户、设备、应用和会话 ID，确认已安装会话表且会话未被删除。重启后需要重新注册模型。 |
| `client_offline` 或工具超时 | 检查一次性票据、`hello` 和 `welcome`、客户端 ID 及心跳。默认心跳间隔 25 秒，空闲超时 60 秒，工具默认等待 180 秒。 |
| `session_unavailable` | 确认请求携带了 `sessionKey` 和 `turnId`，且本轮未结束或取消。再核对 `sessionKey` 与客户端最新终端列表。若原连接已关闭，请选择有效终端后重新发送消息。 |

## 源码导航

| 模块 | 主要职责 |
| --- | --- |
| [ai-agent-app](ai-agent-app) | 启动入口、Spring 配置、Agent 模板和 WebSocket 端点 |
| [ai-agent-api](ai-agent-api) | 接口定义、请求 DTO 和响应模型 |
| [ai-agent-trigger](ai-agent-trigger) | HTTP 控制器、认证过滤器、WebSocket 消息处理与连接注册 |
| [ai-agent-domain](ai-agent-domain) | Agent 装配、聊天、工具调度、用户认证与业务规则 |
| [ai-agent-infrastructure](ai-agent-infrastructure) | MyBatis 持久化、缓存和内存仓储 |
| [ai-agent-types](ai-agent-types) | WebSocket 消息、通用类型与异常定义 |

## 框架教程归档

<details>
<summary>展开原框架的 22 节开发笔记</summary>

以下笔记记录了早期框架的实现过程。章节编号和历史提交号属于原教程，与 RockySSH 的需求分支编号相互独立。当前接口与运行参数以上文为准。

### 第一节：初始化工程

- 提交：`e9f4244`（2026-10-15）
- 分支：`第一节：初始化工程`

**目标**：搭好 DDD 多模块骨架，能编译、能启动、能返回统一响应。

**关键改动**

- 建立 `api / domain / infrastructure / trigger / app / types` 六个模块。
- 根 `pom.xml` 统一管理版本：Spring Boot 3.4.3、Spring AI 1.1.0-M3、ADK 0.4.0。
- `ai-agent-api` 定义统一响应体 `Response<T>`：

```java
public class Response<T> {
    private String code;
    private String info;
    private T data;
}
```

- `ai-agent-app` 提供启动类 `Application`、Dockerfile、构建脚本。

**本节产出**：一个可运行的 Spring Boot 多模块工程，为后续装配体系提供容器和依赖管理。

---

### 第二节：Api 功能测试

- 提交：`336c50f`（2026-10-15）

**目标**：先验证两件事：Spring AI 能调通模型、ADK 的三种 Agent 形态能跑起来。

**关键改动**

- `SprintAiApiTest`：最小化验证 Spring AI 的 OpenAI 兼容调用。
- `LangChainApiTest`：验证 LangChain4j 接入，为后续框架扩展做铺垫。
- `SequenceAgent`：手写 `SequentialAgent`，把“写代码 → 评审 → 重构”串成流水线。
- `LoopAgentTest`：`LoopAgent(maxIterations=5)` 实现“批评 → 修改”的迭代。
- `ParallelAgentTest`：`ParallelAgent` 并行调研多个主题，再由汇总 Agent 合并。

**核心概念**

ADK 的三种工作流 Agent：

| 类型 | 行为 |
|---|---|
| `SequentialAgent` | 子 Agent 按顺序执行，前一个的 `outputKey` 可被后一个引用 |
| `ParallelAgent` | 子 Agent 并发执行，适合独立子任务 |
| `LoopAgent` | 子 Agent 循环执行，直到达到最大轮次或退出条件 |

**验证**：直接运行各个 `main` 方法，观察控制台输出。

---

### 第三节：智能体配置表设计

- 提交：`42dfce7`（2026-10-17）

**目标**：把“硬编码创建 Agent”改成“读 YAML 自动创建”，这是整个框架的起点。

**关键改动**

- 新增配置模型 `AiAgentConfigTableVO`，结构为：

```text
AgentApp（应用）
└── AgentModule（模块）
    ├── AiApi          模型服务地址与密钥
    ├── models         模型列表与参数
    ├── agents         单 Agent 列表
    ├── toolMcp        MCP 工具配置
    ├── skills         Skill 配置
    ├── agentWorkflows 工作流配置
    └── runnerConfig   装配策略与插件
```

- 新增 `AiAgentAutoConfigProperty`，通过 `@ConfigurationProperties` 读取 `ai.agent.config`。
- 新增 `AiAgentAutoConfig`，监听 `ApplicationReadyEvent`，自动装配所有 Agent App。
- 新增 `ai-agent-example.yml` 作为配置模板。

**关键设计**

- `auto-assemble-enabled` 控制是否在启动时装配。
- 配置表的 key 必须和 `agent-app.id` 一致，否则启动时直接报错：

```java
agentAppTables.forEach((key, value) -> {
    if (!key.equals(value.getAgentApp().getId())) {
        throw new RuntimeException("配置校验错误, AppId 上下文应保持一致");
    }
});
```

**本节产出**：配置驱动的基础设施，后续所有装配节点都从这份配置里取数据。

---

### 第四节：装配域结构化定义

- 提交：`3ec865e`（2026-10-18）

**目标**：定义“装配”这个领域本身：请求、上下文、节点、工厂、结果。

**关键类**

| 类 | 作用 |
|---|---|
| `ArmoryCommandEntity` | 装配入参，携带 `AiAgentConfigTableVO` |
| `DynamicContext` | 装配过程上下文，用 Map 在节点之间传递中间产物 |
| `AiAgentRegisterVO` | 装配结果：appName、agentId、agentName、Runner |
| `IArmoryService` / `ArmoryService` | 装配入口 |
| `AbstractArmorySupport` | 节点基类：路由、动态注册 Bean |
| `DefaultArmoryFactory` | 返回装配树根节点 |
| `RootArmoryNode` | 装配树起点 |

**装配上下文**

```java
public class DynamicContext {
    public static final String CONTEXT_KEY_OPEN_AI_API = "context_key_open_ai_api";
    public static final String CONTEXT_KEY_CHAT_MODELS = "context_key_chat_models";
    public static final String CONTEXT_KEY_AGENTS = "context_key_agents";
    // workflow 相关 key...
}
```

**动态注册 Bean**

Runner 和 Agent 需要在运行时注册进 Spring 容器，方便后续按名字取用：

```java
protected synchronized <T> void registerBean(String beanName, Class<T> beanClass, T beanInstance) {
    DefaultListableBeanFactory beanFactory =
            (DefaultListableBeanFactory) applicationContext.getAutowireCapableBeanFactory();

    BeanDefinitionBuilder builder =
            BeanDefinitionBuilder.genericBeanDefinition(beanClass, () -> beanInstance);
    BeanDefinition definition = builder.getRawBeanDefinition();
    definition.setScope(BeanDefinition.SCOPE_SINGLETON);

    if (beanFactory.containsBeanDefinition(beanName)) {
        beanFactory.removeBeanDefinition(beanName);
    }
    beanFactory.registerBeanDefinition(beanName, definition);
}
```

**本节产出**：装配树的骨架，后续每一节都是往树里加一个节点。

---

### 第五节：装配 AiApiNode 节点

- 提交：`0ed3d6b`（2026-10-18）

**目标**：根据配置构建 `OpenAiApi`，供模型节点复用。

**核心逻辑**

```java
OpenAiApi openAiApi = OpenAiApi.builder()
        .baseUrl(aiApi.getBaseUrl())
        .apiKey(aiApi.getApiKey())
        .completionsPath(defaultIfBlank(aiApi.getCompletionsPath(), "/v1/chat/completions"))
        .embeddingsPath(defaultIfBlank(aiApi.getEmbeddingsPath(), "/v1/embeddings"))
        .build();

dynamicContext.setVal(DynamicContext.CONTEXT_KEY_OPEN_AI_API, openAiApi);
```

**要点**

- 兼容所有 OpenAI 协议的服务（DeepSeek、通义、vLLM 等），只需要改 `base-url`。
- 构建完成后把对象放入上下文，下一节点直接取，避免重复创建。

---

### 第六节：装配 ChatModelNode 节点

- 提交：`c822f6f`（2026-10-18）

**目标**：把配置里的模型列表转换成 `OpenAiChatModel`，同时把工具和 Skill 挂到模型的默认参数上。

**核心流程**

1. 遍历 `models`，为每个模型创建 `OpenAiChatOptions`。
2. 装配 MCP 工具，把 `ToolCallback` 加入 options。
3. 装配 Skill，把 `SkillsTool` 产物加入 options。
4. 应用模型参数（temperature、topP、maxTokens）。
5. 构建 `OpenAiChatModel`，以 `modelId` 为 key 存入上下文。

```java
OpenAiChatOptions options = new OpenAiChatOptions();
options.setModel(model.getModelName());
options.setToolCallbacks(new ArrayList<>());

armoryOpenAiChatOptionsTool(toolMcp, options);
armoryOpenAiChatOptionsSkill(skills, options);
armoryOpenAiChatOptionsConfig(model.getModelConfig(), options);

OpenAiChatModel chatModel = OpenAiChatModel.builder()
        .openAiApi(openAiApi)
        .defaultOptions(options)
        .build();
```

**为什么工具挂在模型上**

模型默认参数里的 `toolCallbacks` 会参与每一轮对话；Spring AI 的 `OpenAiChatModel` 在收到工具调用时，会在内部完成“调用工具 → 把结果回填给模型”的循环，ADK 只需要看到最终文本。

---

### 第七节：装配 AgentNode 节点

- 提交：`5771170`（2026-10-19）

**目标**：把“模型”包装成 ADK 的 `LlmAgent`。

**核心代码**

```java
LlmAgent agent = LlmAgent.builder()
        .model(new MySpringAI(models.get(agentConfig.getAgentModelId())))
        .name(agentConfig.getAgentName())
        .description(agentConfig.getDesc())
        .instruction(agentConfig.getInstruction())
        .outputKey(agentConfig.getOutputKey())
        .build();
```

**要点**

- `MySpringAI` 是第 17 节的重点：它继承 ADK 的 `BaseLlm`，内部转调 Spring AI。
- `output-key` 用于工作流里把上一个 Agent 的输出传给下一个 Agent，例如 `{generated_code?}`。
- 所有 Agent 按 `agentId` 存入 `DynamicContext.CONTEXT_KEY_AGENTS`。

---

### 第八～九节：装配 AgentWorkflowNode 及其子节点

- 提交：`262f86f`（2026-10-19）

**目标**：支持工作流，并解决工作流之间的依赖顺序问题。

**核心难点：依赖分析与拓扑排序**

一个工作流可能依赖另一个工作流，例如 `ResearchPipeline` 依赖 `ParallelResearch`。装配时必须先构建被依赖的节点。

```text
workflowDependencyTable:
  ParallelResearch -> []                 （只依赖单 Agent）
  ResearchPipeline -> [ParallelResearch] （依赖另一个工作流）
```

`buildAgentWorkflowsInitSeq` 做一个简化版拓扑排序：

- 每轮扫描依赖表；
- 依赖已经全部完成的节点加入结果；
- 扫描轮数超过节点数仍有未加入的节点，说明存在循环依赖，直接抛异常。

**子节点**

| 节点 | 构建的 ADK 对象 |
|---|---|
| `SequentialAgentArmoryNode` | `SequentialAgent` |
| `ParallelAgentArmoryNode` | `ParallelAgent` |
| `LoopAgentArmoryNode` | `LoopAgent` + `maxIterations` |

三个节点结构一致：取当前工作流元信息 → 找到所有子 Agent → 构建工作流 → 放回 `CONTEXT_KEY_AGENTS` → 动态注册 Bean → 回到 `AgentWorkflowArmoryNode` 继续下一个。

**本节产出**：工作流能力，以及“工作流可以嵌套”的基础。

---

### 第十节：装配 RunnerNode 节点

- 提交：`9461055`（2026-10-20）

**目标**：为每个 Agent 创建 ADK `Runner`，并注册成 Spring Bean。

**Runner 的组成**

```java
new Runner(
    agent,
    appName,
    new InMemoryArtifactService(),
    new DropPartialSessionService(new InMemorySessionService()),
    new InMemoryMemoryService(),
    plugins
);
```

**装配策略**

| 策略 | 行为 |
|---|---|
| `main` | 只给 `runner-config.main` 指定的 Agent 创建 Runner |
| `all` | 给配置里出现的每个 Agent / Workflow 都创建 Runner |

**注册结果**

Bean 名使用 `appId + "-" + agentId`，后续 `ChatService` 通过这个 key 取 Runner：

```java
AiAgentRegisterVO registerVO = AiAgentRegisterVO.builder()
        .appName(appName)
        .agentId(appAgentId + "-" + agentId)
        .agentName(agentName)
        .agentDesc(agentDesc)
        .runner(runner)
        .build();

registerBean(appAgentId + "-" + agentId, AiAgentRegisterVO.class, registerVO);
```

---

### 第十一节：装配流程和模型对话测试

- 提交：`76cd350`（2026-10-20）

**目标**：第一次端到端验证“装配结果可以被调用”。

**做法**

- `TestArmoryNode` 启动 Spring 上下文，手动触发装配；
- 从上下文中取出 `AiAgentRegisterVO` 和 `Runner`；
- 调用 `runner.runAsync(...)`，收集事件并打印输出。

**验证点**

- 配置里的 API Key、模型名、指令是否正确；
- Agent 是否真的返回了模型输出；
- `outputKey` 是否按预期写入会话状态。

---

### 第十二节：增强 RunnerNode 节点装配多个 Agent

- 提交：`12cc7b0`（2026-10-21）

**目标**：从“一个应用一个 Runner”升级为“一个应用多个 Runner”。

**关键改动**

- `all` 策略下遍历 `CONTEXT_KEY_AGENTS`，为每个 Agent 单独创建 Runner。
- 注册 bean 名统一为 `appId-agentId`，解决多 Agent 重名问题。
- `TestArmoryNode` 增加遍历所有已注册 Runner 的测试。

**后续影响**：前端查询 Agent 列表时，只返回真正装配成功的 Agent。

---

### 第十三节：优化工作流 Node 节点的流转代码

- 提交：`b919d16`（2026-10-21）

**目标**：去掉三个工作流节点里重复的流转代码。

**优化点**

- `AgentWorkflowArmoryNode` 统一维护初始化序列和当前下标 `AtomicInteger`。
- 子节点只负责“构建自己的 Agent”，不再各自处理路由计数。
- 路由逻辑集中在 `get()`：

```java
initSeq = 上下文中的初始化顺序;
current = 上下文中的当前下标;

if (initSeq 为空 || current >= initSeq.size()) {
    return runnerArmoryNode;
}
return 按类型路由到 sequential / parallel / loop 节点;
```

**收益**：新增工作流类型时只需要实现一个节点，不用复制一整段控制逻辑。

---

### 第十四节：Mcp 工具装配优化和 Bug 修复

- 提交：`c1e95d8`（2026-10-21）

**目标**：统一四类 MCP 工具的创建方式。

**设计**

```text
IToolMcpCreateService
├── LocalToolMcpCreateService      本地 Spring Bean
├── SseToolMcpCreateService        远程 SSE
├── StdioToolMcpCreateService      本地子进程
└── StreamHttpToolMcpCreateService Streamable HTTP
        ▲
        └── DefaultToolMcpCreateServiceFactory 按类型选择
```

**核心抽象**

```java
public interface IToolMcpCreateService {
    List<ToolCallback> buildToolCallbacks(AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp);
}
```

**SSE 的关键代码**

```java
HttpClientSseClientTransport transport = HttpClientSseClientTransport
        .builder(baseUri)
        .sseEndpoint(sseEndpoint)
        .build();

McpSyncClient client = McpClient.sync(transport)
        .requestTimeout(Duration.ofMillis(config.getRequestTimeout()))
        .build();

client.initialize();
```

**本地 MCP**：配置里写的 `name` 是 Spring Bean 名，通过 `applicationContext.getBean(name)` 拿到 `ToolCallbackProvider`，再转成 `ToolCallback`。

**修复点**：单个 MCP 初始化失败只记录日志，不阻断整个应用装配。

---

### 第十五节：优化日志和注释，判空修复

- 提交：`ba2bca9`（2026-10-22）

**目标**：提高装配阶段的可观测性和容错性。

**关键改动**

- `LocalMcpToolConfig` 正式注册本地工具 Bean。
- 各 MCP 实现增加初始化日志、失败日志和空配置保护。
- `ArmoryService` 对单个 App 的装配异常做隔离：一个 App 失败不影响其他 App。
- 补充字段注释和判空逻辑，减少 NPE。

**本节产出**：装配失败时能快速定位是哪个 App、哪个工具、哪个模型。

---

### 第十六节：添加插件、优化代码

- 提交：`98c4e1c`（2026-10-22）

**目标**：引入 ADK 插件机制，并整理包结构。

**插件**

| 插件 | 作用 |
|---|---|
| `AgentLogPlugin` | 继承 ADK 的 `LoggingPlugin`，输出 Agent 生命周期日志 |
| `AgentRunningTracePlugin` | 自定义插件，记录用户消息、Agent 名称/描述、当前模型 |

```java
@Override
public Maybe<Content> onUserMessageCallback(InvocationContext ctx, Content userMessage) {
    log.info("用户消息: {}", userMessage.text());
    return super.onUserMessageCallback(ctx, userMessage);
}
```

插件在 YAML 的 `runner-config.plugins` 中按 Bean 名启用：

```yaml
runner-config:
  plugins:
    - "AgentRunningTracePlugin"
    - "AgentLogPlugin"
```

**包结构**：MCP、Skill、插件统一收拢到 `armory.matter` 下，装配节点与“物料”分离。

---

### 第十七节：SpringAI 和 ADK 支持多模态

- 提交：`81ef04a`（2026-10-22）

**目标**：让 ADK 的 Agent 真正跑在 Spring AI 的模型上，并支持图片等二进制输入。

**两个补丁类**

1. `MySpringAI extends BaseLlm`
   - 实现 `generateContent(LlmRequest, boolean stream)`；
   - 流式：`streamingChatModel.stream(prompt)` 转成 `Flowable<LlmResponse>`；
   - 非流式：`chatModel.call(prompt)` 转成单个 `LlmResponse`；
   - 处理工具调用事件、文本聚合、结束原因、可观测性。

2. `MyMessageConverter extends MessageConverter`
   - 把 ADK 的 `inlineData`（字节）和 `fileData`（URI）转成 Spring AI 的 `Media`；
   - 调用父类转换后，把媒体挂到 `UserMessage` 上。

**流式聚合的关键逻辑**

```java
StringBuilder textAccumulator = new StringBuilder();

responseFlux.subscribe(
    chatResponse -> {
        LlmResponse partial = converter.toLlmResponse(chatResponse, true);
        // 工具调用片段不参与文本聚合
        if (!toolPart) { 追加文本到 textAccumulator; }
        emitter.onNext(partial.toBuilder().partial(!toolPart).build());
    },
    error -> emitter.onError(...),
    () -> {
        // 流结束：把完整文本作为 final 事件交给 ADK
        if (textAccumulator.length() > 0) {
            emitter.onNext(LlmResponse.builder()
                    .content(Content.builder().role("model")
                            .parts(Part.fromText(textAccumulator.toString())).build())
                    .partial(false)
                    .turnComplete(true)
                    .finishReason(...)
                    .build());
        }
        emitter.onComplete();
    }
);
```

**为什么需要聚合事件**

ADK 的 `outputKey` 依赖 `turnComplete=true` 的最终事件。纯文本流只产生 partial 事件，没有最终事件，工作流就取不到上一个 Agent 的输出。

---

### 第十八节：ChatService 服务

- 提交：`2cdd5ef`（2026-10-23）

**目标**：把“装配好的 Runner”封装成可复用的对话服务。

**核心实体**

| 实体 | 作用 |
|---|---|
| `UserSession` | app + agent + user 组成的会话空间 |
| `ChatCommandEntity` | 文本、文件、内联二进制、workDir 等入参 |
| `ChatResultEntity` | 同步对话结果 |
| `StreamChatResultEntity` | 流式对话结果，内含 `Flowable<Event>` |

**会话管理**

第 24 项起，`SnapshotSessionService` 同时服务于 ADK Runner 和会话查询，`SessionSnapshotStore` 负责版本化读写。每个登录用户在同一客户端上最多可创建三个会话。

**同步对话**

```java
runner.runAsync(userId, sessionId, Content.fromParts(Part.fromText(message)))
      .blockingForEach(event -> outputs.add(event.stringifyContent()));
```

**流式对话**

```java
RunConfig runConfig = RunConfig.builder()
        .setStreamingMode(RunConfig.StreamingMode.SSE)
        .build();

Flowable<Event> events = runner.runAsync(userId, sessionId, content, runConfig);
```

**会话历史控制**

`DropPartialSessionService` 包装 `SnapshotSessionService`：

- partial 事件只透传给 SSE，不写入会话历史；
- 一轮成功完成后一次性保存可见文本；
- 取消或失败时丢弃工作副本，已提交的历史保持不变。

---

### 第十九节：Chat Controller 实现

- 提交：`797f8de`（2026-10-24）

**目标**：把 ChatService 暴露成 HTTP 接口。

**接口**

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/ai-agent/api/v1/query_all_agent_app_info` | 查询所有 Agent App |
| GET | `/ai-agent/api/v1/query_app_agent_info` | 查询某个 App 下的 Agent |
| POST | `/ai-agent/api/v1/query_user_session` | 查询用户会话 |
| POST | `/ai-agent/api/v1/chat` | 同步对话 |
| POST | `/ai-agent/api/v1/stream_chat` | SSE 流式对话 |

**统一响应**

```json
{
  "code": "0000",
  "info": "成功",
  "data": { }
}
```

**SSE 事件格式**

服务端每个事件都是一行 JSON：

```text
data:{"type":"start","data":{"sessionId":"..."}}
data:{"type":"delta","data":{"content":"你","author":"CommonAgent"}}
data:{"type":"done","data":{"finishReason":"stop"}}
data:{"type":"error","data":{"message":"..."}}
```

**流式去重**

- 有 partial 时，跳过最后的聚合事件，避免整段内容重复下发；
- 无 partial 时，聚合事件照常下发；
- 错误时先发 `error` 事件，再 `complete()` 正常结束，不要用 `completeWithError()`，否则客户端可能收不到流结束信号。

---

### 第二十节：文件上传，对话实现附加文件

- 提交：`7c74a85`（2026-10-24）

**目标**：支持图片 / PDF 附件对话。

**核心组件**

| 组件 | 作用 |
|---|---|
| `IFilesUploadService` / `FileUploadService` | 文件存储、读取、存在性判断 |
| `MimeTypeDetector` | 根据文件头识别真实 MIME，防止伪造后缀 |
| `PdfTextExtractor` | PDF 文本抽取 |
| `UploadProperties` | 上传目录、大小限制、访问前缀 |
| `WebMvcConfig` | `/files/**` 静态资源映射 |

**安全点**

- MIME 白名单：`jpeg/png/gif/webp/bmp/pdf`；
- 单文件 10MB、单次 90MB；
- 存储路径 `root + yyyy/MM/dd + uuid.ext`，严格校验 `normalize` 后仍在根目录内。

**PDF 的处理**

当前模型如果不支持文件内容块，PDF 会先抽取文本，再作为普通文本拼进 Prompt：

```text
【用户上传的PDF文件内容】
...
```

**多模态图片**

图片以 `inlineData` 进入 `ChatCommandEntity`，再由 `MyMessageConverter` 转成 Spring AI `Media`，最终作为多模态输入发给模型。

---

### 第二十一节：内部工具丰富

- 提交：`78a8b52`（2026-10-25）

**目标**：给 Agent 提供文件读写和终端执行能力。

**两个工具服务**

| 服务 | 能力 |
|---|---|
| `FileToolService` | readFile、writeFile、listDirectory、createDirectory、deletePath、getFileInfo |
| `TerminalToolService` | executeCommand |

**注册方式**

```java
@Bean("fileToolCallbackProvider")
public ToolCallbackProvider fileTools(FileToolService service) {
    return MethodToolCallbackProvider.builder().toolObjects(service).build();
}
```

然后在 YAML 的 `tool-mcp.local` 里写 Bean 名即可。

**安全设计**

- 所有路径限制在工作根目录内，拒绝 `` 和软链接越界；
- 终端命令不经过 shell，禁止管道、重定向、通配符；
- 命令黑名单：删除、提权、网络传输、shell/解释器、包装命令等；
- 参数黑名单：如 `find -exec`、`git -c`、`tar --to-command`；
- 子进程环境变量清空，`HOME` 指向工作目录，避免读取用户密钥；
- 超时 30 秒（最大 120 秒），超时终止整个进程树。

**设计取舍**：牺牲了一部分命令能力，换取“模型即使被诱导也无法直接执行危险操作”的安全边界。

---

### 第二十二节：Skill 装配

- 提交：`4a3b2e0`（2026-10-25）

**目标**：接入 Anthropic 风格的 Skill，并完善工作目录与流式错误处理。

#### 1. Skill 配置

```yaml
skills:
  - type: "dir"
    path: "/path/to/skills"
  - type: "resource"
    path: "agent/skills"
```

- `dir`：本机绝对路径；
- `resource`：classpath 下的技能目录。

#### 2. 统一构建一个 Skill 工具

`SkillsTool.build()` 固定生成名为 `Skill` 的 `ToolCallback`。如果每个 skill 源各 build 一次，就会产生多个同名工具，Spring AI 会直接报：

```text
Multiple tools with the same name (Skill) found in ToolCallingChatOptions
```

正确做法是把所有源加到同一个 Builder，只 build 一次：

```java
SkillsTool.Builder builder = SkillsTool.builder();
for (var skill : skills) {
    if (DIR.equals(skill.getType())) {
        builder.addSkillsDirectory(skill.getPath());
    } else if (RESOURCE.equals(skill.getType())) {
        builder.addSkillsResource(new ClassPathResource(skill.getPath()));
    }
}
return List.of(builder.build());
```

#### 3. 工作目录

- `WorkspaceRegistry`：按 sessionId 记录工具根目录，未指定时回退默认目录 `~/ai-agent-framework-workspace`；
- `WorkspaceBeforeModelCallback`：模型调用前把目录写入 `LlmRequest.config.labels`；
- `MySpringAI`：读取 label，放进 `OpenAiChatOptions.toolContext`；
- `FileToolService` / `TerminalToolService`：从 `ToolContext` 取目录，实现“每个会话一个工作目录”。

#### 4. 目录浏览接口

`GET /ai-agent/api/v1/query_directories?path=...` 返回当前目录的子目录列表，供前端选择工作目录。

#### 5. 流式结束原因

- 从 Spring AI 的 `ChatResponse` 提取 `finishReason`；
- 映射后写入最终 `LlmResponse`；
- Controller 在 `done` 事件里透传，例如 `stop`、`max_tokens`。

#### 6. SSE 错误处理

- 出错时先下发 `error` 事件，再 `complete()`；
- 不使用 `completeWithError()`，避免连接一直挂着、前端一直显示“正在执行”。

</details>
