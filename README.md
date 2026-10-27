# AI Agent FrameWork实战教程：从零搭建配置驱动的智能体平台

脚手架你可以理解为是一个工程模板框架，通过简单的配置即可完成初始化项目工程（IntelliJ IDEA）的搭建，并在工程内提供最为常用的基础服务，免去大家每次做新的项目，都要手动搭建工程的过程。那么搭建一个AI Agent就可使用脚手架快速完成，以嵌入到不同的领域业务，快速完成对应领域的AI Agent开发。

在互联网公司中，项目通常分为两类：一类是源自产品业务的需求，另一类则是由研发驱动的纯技术项目（或由基架部门专门负责的技术产品）。后者的初衷在于解决研发在响应业务需求时，频繁且重复的工作负担，同时推动需求制定的统一标准化。

随着2025年起互联网公司纷纷通过AI赋能业务，推动各场景的效率提升，构建多样化的AI Agent智能体业务应用将成为常态。面对大量复杂的工程搭建需求，亟需一套统一的标准化框架，能够快速创建项目，显著降低用户的使用门槛和开发成本。

## 目录

1. [项目定位与技术栈](#一项目定位与技术栈)
2. [模块结构与整体架构](#二模块结构与整体架构)
3. [运行准备](#三运行准备)
4. [逐节教程](#四逐节教程)
5. [核心机制专题](#五核心机制专题)
6. [接口一览与调用示例](#六接口一览与调用示例)
7. [常见问题与排查](#七常见问题与排查)
8. [后续演进方向](#八后续演进方向)
9. [附录：提交节点对照表](#附录提交节点对照表)

---

## 一、项目定位与技术栈

这个项目不是“调用一次大模型 API”的 Demo，而是一套**配置驱动的 AI Agent 装配框架**：

- 用 YAML 描述 Agent 应用、模型、单 Agent、工作流、MCP 工具和 Skill；
- 应用启动后由装配树自动构建 `OpenAiChatModel → LlmAgent → Workflow → Runner`；
- 对外提供同步对话、SSE 流式对话、文件上传和会话查询接口；
- Agent 支持工具调用（MCP / 本地工具）、Skill、多模态输入和多 Agent 工作流。

### 技术栈

| 层次 | 选型 | 版本 |
|---|---|---|
| 语言 / 构建 | Java + Maven | 17 |
| 基础框架 | Spring Boot | 3.4.3 |
| 模型接入 | Spring AI（OpenAI 兼容） | 1.1.0-M3 |
| Agent 运行时 | Google ADK | 0.4.0 |
| ADK ↔ Spring AI 桥接 | google-adk-spring-ai | 0.4.0 |
| Skill 支持 | spring-ai-agent-utils（SkillsTool） | 0.4.2 |
| MCP | spring-ai MCP Client / MCP Java SDK | 随 Spring AI |
| 装配树 | xfg-wrench-starter-design-framework | 3.0.0 |
| 持久化 / 脚手架 | MyBatis、MySQL | 随项目 |
| 文件处理 | Apache PDFBox | 3.0.4 |

### 设计目标

1. **配置即应用**：新增一个 Agent 应用不需要写新的 Java 装配代码，只改 YAML。
2. **可组合**：单 Agent、顺序/并行/循环工作流可以互相嵌套。
3. **可扩展**：模型、MCP 工具、Skill、插件都通过工厂或配置扩展。
4. **可观测**：插件记录用户消息、Agent 生命周期、LLM 请求响应；流式链路透传结束原因。

---

## 二、模块结构与整体架构

### 模块职责

| 模块 | 职责 |
|---|---|
| `ai-agent-api` | 对外接口定义、请求/响应 DTO |
| `ai-agent-domain` | 核心领域：装配节点、Agent、ChatService、MCP、Skill、文件服务 |
| `ai-agent-infrastructure` | 基础设施（当前主要是脚手架预留包） |
| `ai-agent-trigger` | HTTP 触发器：Agent / 文件上传 Controller |
| `ai-agent-app` | Spring Boot 启动、配置类、YAML 资源、Dockerfile |
| `ai-agent-types` | 常量、枚举、异常等通用类型 |

### 装配链路

```text
ApplicationReadyEvent
        │
        ▼
ArmoryService.acceptArmoryAgents(tables)
        │
        ▼
DefaultArmoryFactory.armoryStrategyHandler()
        │
        ▼
RootArmoryNode
   → AiApiArmoryNode         构建 OpenAiApi
   → ChatModelArmoryNode     构建 OpenAiChatModel + 工具 + Skill
   → AgentArmoryNode         构建 LlmAgent（内部包 MySpringAI）
   → AgentWorkflowArmoryNode 分析依赖、拓扑排序
        → SequentialAgentArmoryNode
        → ParallelAgentArmoryNode
        → LoopAgentArmoryNode
   → RunnerArmoryNode        构建 Runner，注册到 Spring 容器
```

每个节点都继承 `AbstractArmorySupport`，实现 `doApply` 做本节点装配，实现 `get` 返回下一个节点；`router()` 负责把控制权交给下一个节点。

### 对话链路

```text
AgentServiceController
   → ChatService
      → Runner.runAsync(userId, sessionId, Content)
         → ADK 执行 Agent / Workflow
            → MySpringAI.generateContent(LlmRequest)
               → Spring AI OpenAiChatModel.call/stream
                  → 模型 / 工具 / Skill
   → SSE 推送给前端（start / delta / done / error）
```

---

## 三、运行准备

### 环境

- JDK 17
- Maven 3.8+
- MySQL 8（脚手架默认连接 `127.0.0.1:3306`）
- 一个 OpenAI 兼容的模型服务（示例使用 DeepSeek）

### 配置

`ai-agent-app/src/main/resources/application.yml` 只负责激活 profile：

```yaml
spring:
  config:
    name: ai-agent-app
  profiles:
    active: dev
```

`application-dev.yml` 负责端口、数据源、上传目录，并导入 Agent 配置：

```yaml
server:
  port: 8091

spring:
  config:
    import:
      - classpath:agent/ai-agent.yml

app:
  upload:
    local-dir: ./data/upload
    base-url: ""
    url-prefix: /files
    max-size: 10485760
    absolute-uri: true
```

Agent 配置位于 `agent/ai-agent.yml`。仓库里提供的是 `ai-agent-example.yml` 模板，使用时复制一份并填入真实 `api-key`，不要让密钥进入版本库。

### 启动

```bash
mvn -pl ai-agent-app -am spring-boot:run
```

或者直接在 IDE 中运行 `cn.syo.Application`。启动后 `ApplicationReadyEvent` 会触发自动装配，日志中可以看到每个 Agent App 的装配过程。

### 数据与文件

- 会话默认使用 ADK 的 `InMemorySessionService`，重启后会话丢失；生产环境应替换为持久化实现。
- 上传文件默认落在 `./data/upload`，通过 `/files/**` 提供只读预览。

---

## 四、逐节教程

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

```java
Map<UserSession, Map<String, Session>> sessions = new ConcurrentHashMap<>();
```

- 新建会话时调用 `runner.sessionService().createSession(appName, userId)`；
- 按 `UserSession → sessionId → Session` 三级索引；
- 提供 `getSession / getOneSession / getUserSessions` 给 Controller 使用。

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

`DropPartialSessionService` 包装 ADK 的 `InMemorySessionService`：

- partial 事件只透传给 SSE，不写入会话历史；
- 只有 `partial=false` 的最终事件落库；
- 一轮失败时按基线回滚本轮写入的事件。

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

---

## 五、核心机制专题

### 5.1 装配树

- 每个节点只关心一件事：从上下文取输入、产出结果、放回上下文；
- 节点之间不直接依赖，通过 `DynamicContext` 解耦；
- 新增能力 = 新增节点 + 在 `get()` 里插入路由。

### 5.2 Spring AI 与 ADK 的边界

| 能力 | 由谁负责 |
|---|---|
| Agent 编排、工作流、会话、工具调用循环 | ADK |
| 模型调用、工具执行、流式 chunk | Spring AI |
| 桥接 | `MySpringAI` + `MyMessageConverter` |

### 5.3 流式事件模型

```text
partial=true   增量文本，前端逐字显示，不写会话历史
partial=false  最终聚合文本，写会话历史，驱动 outputKey
tool call      单独事件，参与工具执行，不参与文本聚合
```

前端展示时只消费 partial；历史与工作流依赖 final；Controller 负责去重。

### 5.4 会话与历史

- ADK `InMemorySessionService` 保存事件；
- `DropPartialSessionService` 过滤 partial；
- 一轮失败回滚本轮事件；
- 生产环境建议替换为持久化 SessionService。

### 5.5 MCP 与 Skill 的区别

| 维度 | MCP | Skill |
|---|---|---|
| 来源 | 远端/本地 MCP Server | `SKILL.md` 目录或 classpath 资源 |
| 暴露方式 | MCP 协议转换出的工具 | 一个名为 `Skill` 的工具 + 工具描述里的技能清单 |
| 适用场景 | 搜索、数据库、外部系统 | 领域知识、操作手册、脚本流程 |

---

## 六、接口一览与调用示例

### 同步对话

```bash
curl -s -X POST http://127.0.0.1:8091/ai-agent/api/v1/chat \
  -H 'Content-Type: application/json' \
  -d '{
    "appId":"CommonAgentApp",
    "agentId":"CommonAgent",
    "userId":"syo",
    "texts":["你好"],
    "stream":false
  }'
```

### 流式对话

```bash
curl -N -X POST http://127.0.0.1:8091/ai-agent/api/v1/stream_chat \
  -H 'Content-Type: application/json' \
  -H 'Accept: text/event-stream' \
  -d '{
    "appId":"CommonAgentApp",
    "agentId":"CommonAgent",
    "userId":"syo",
    "texts":["介绍一下你自己"],
    "stream":true
  }'
```

### 目录浏览

```bash
curl -s 'http://127.0.0.1:8091/ai-agent/api/v1/query_directories?path=/Users/example/Code'
```

---

## 七、常见问题与排查

### 1. `Multiple tools with the same name (Skill)`

原因：每个 skill 源分别 `SkillsTool.build()`，生成多个同名工具。

解决：所有源加进同一个 `SkillsTool.Builder`，只 build 一次（见第二十二节）。

### 2. 前端一直显示“正在执行”

原因：SSE 出错时使用 `completeWithError()`，已提交的 `text/event-stream` 响应进入错误分发，客户端收不到结束信号。

解决：先发 `error` 事件，再 `complete()`；前端收到 `error` 即停止等待并复位按钮。

### 3. 流式回答末尾少一段

原因：Controller 在已有 partial 时会丢弃最终聚合事件；如果模型最后的内容只出现在聚合事件里，就会丢。

解决：确保增量与聚合来自同一份文本；需要时对比 `textAccumulator` 与 partial 拼接结果。

### 4. 不知道回答为什么结束

解决：使用 `done` 事件里的 `finishReason`。`max_tokens` 表示被输出上限截断，`stop` 表示正常结束。

### 5. 工作流循环依赖

现象：启动时抛 `AgentWorkflow循环依赖异常`。

解决：检查 `sub-agents` 是否形成环；拓扑排序只能处理有向无环图。

### 6. MCP 初始化失败

现象：日志出现 `tool xxx mcp init fail`。

解决：检查 Base URI、endpoint、API Key、超时；单个 MCP 失败不会阻断其他 Agent 装配。

### 7. PDF 上传后模型说看不到内容

原因：模型不支持文件内容块，或 PDF 是扫描件。

解决：项目会先抽取 PDF 文本；扫描件需要 OCR，或换支持视觉的模型。

---

## 八、后续演进方向

当前项目是一个单体 DDD 应用，但已经具备拆分的基础：

1. **鉴权服务**：独立 `ai-auth`，JWT + Redis，网关统一验签；
2. **API 网关**：`/auth/**` 转发认证服务，`/ai-agent/**` 校验 JWT 后注入用户身份；
3. **服务发现与配置中心**：Nacos；
4. **会话持久化**：把 `InMemorySessionService` 换成数据库实现；
5. **可观测性**：链路追踪、指标、结构化日志。

注意：Java 17 / Spring Boot 3.4 的新服务与 Java 8 / Spring Boot 2.7 的老服务不要共享公共 jar，通过 HTTP/JSON 或 MQ 通信。

---

## 附录：提交节点对照表

| 节 | 日期 | Commit | 分支 | 主题 |
|---|---|---|---|---|
| 1 | 2026-10-15 | `e9f4244` | 第一节：初始化工程 | DDD 多模块骨架 |
| 2 | 2026-10-15 | `336c50f` | 第二节：Api功能测试 | Spring AI / ADK 三种 Agent |
| 3 | 2026-10-17 | `42dfce7` | 第三节：智能体配置表设计 | YAML 配置驱动 |
| 4 | 2026-10-18 | `3ec865e` | 第四节：装配域结构化定义 | 装配树骨架 |
| 5 | 2026-10-18 | `0ed3d6b` | 第五节：装配AiApiNode节点 | OpenAiApi |
| 6 | 2026-10-18 | `c822f6f` | 第六节：装配ChatModelNode节点 | ChatModel + 工具 |
| 7 | 2026-10-19 | `5771170` | 第七节：装配AgentNode节点 | LlmAgent |
| 8-9 | 2026-10-19 | `262f86f` | 第八～九节：装配AgentWorkflowNode节点及其子节点 | 工作流 + 拓扑排序 |
| 10 | 2026-10-20 | `9461055` | 第十节：装配RunnerNode节点 | Runner 与 Bean 注册 |
| 11 | 2026-10-20 | `76cd350` | 第十一节：装配流程和模型对话测试 | 首次端到端对话 |
| 12 | 2026-10-21 | `12cc7b0` | 第十二节：增强RunnerNode节点装配多个Agent | main / all 策略 |
| 13 | 2026-10-21 | `b919d16` | 第十三节：优化工作流Node节点的流转代码 | 统一流转逻辑 |
| 14 | 2026-10-21 | `c1e95d8` | 第十四节：Mcp工具装配优化和Bug修复 | 四类 MCP |
| 15 | 2026-10-22 | `ba2bca9` | 第十五节：添加日志、注释 | 容错与可观测性 |
| 16 | 2026-10-22 | `98c4e1c` | 第十六节：添加插件、优化代码 | 插件机制 |
| 17 | 2026-10-22 | `81ef04a` | 第十七节：SpringAI和ADK支持多模态 | 桥接与多模态 |
| 18 | 2026-10-23 | `2cdd5ef` | 第十八节：ChatService服务 | 对话服务 |
| 19 | 2026-10-24 | `797f8de` | 第十九节：Controller实现 | HTTP / SSE |
| 20 | 2026-10-24 | `7c74a85` | 第二十节：文件上传，对话实现附加文件 | 上传与多模态 |
| 21 | 2026-10-25 | `78a8b52` | 第二十一节：内部工具丰富 | 文件 / 终端工具 |
| 22 | 2026-10-25 | `4a3b2e0` | 第二十二节：Skill装配 | Skill、工作目录、finishReason |

---

## 结语

这套项目的核心不是“用了多少框架”，而是三层抽象：

1. **配置抽象**：用 YAML 描述一个 Agent 应用；
2. **装配抽象**：用装配树把配置翻译成 ADK / Spring AI 对象；
3. **运行抽象**：用 Runner + Session 把对话变成可复用服务。

掌握这三层之后，增加模型、工具、Skill、工作流，都只是往对应层里加一个实现，而不是重写整个工程。
