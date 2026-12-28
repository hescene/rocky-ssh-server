package cn.syo.domain.agent.service.armory.node;

import cn.syo.domain.agent.service.armory.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.matter.mcp.IToolMcpCreateService;
import cn.syo.domain.agent.service.armory.matter.mcp.factory.DefaultToolMcpCreateServiceFactory;
import cn.syo.domain.agent.service.armory.matter.skill.ISkillCreateService;
import cn.syo.domain.common.ModelUrlPolicy;
import cn.syo.domain.common.SafeOpenAiHttpClient;
import cn.syo.types.common.Constants;
import com.openai.client.OpenAIClientAsyncImpl;
import com.openai.client.OpenAIClientImpl;
import com.openai.core.ClientOptions;
import com.openai.credential.BearerTokenCredential;
import io.jsonwebtoken.lang.Collections;
import io.netty.util.internal.StringUtil;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.openai.AbstractOpenAiOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

/**
 * @author syo
 * @description ChatModel装配节点
 * @date 2026-10-18 01:49
 */
@Slf4j
@Service
public class ChatModelArmoryNode extends AbstractArmorySupport {

    @Resource
    AgentArmoryNode agentArmoryNode;

    @Resource
    DefaultToolMcpCreateServiceFactory defaultToolMcpCreateServiceFactory;

    @Resource
    ISkillCreateService skillCreateService;

    @Autowired(required = false)
    private ModelUrlPolicy modelUrlPolicy;

    private ModelUrlPolicy urlPolicy() {
        return modelUrlPolicy == null ? ModelUrlPolicy.strict() : modelUrlPolicy;
    }

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {

        log.info("🛠 ChatModelArmoryNode 节点开始装配...");

        // 1. 框架类型等必要参数
        String frameType = requestParameter.getAiAgentConfigTableVO().getAgentApp().getFrameType();
        List<AiAgentConfigTableVO.AgentModule.ChatModel> models = requestParameter.getAiAgentConfigTableVO().getAgentModule().getModels();
        AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp = requestParameter.getAiAgentConfigTableVO().getAgentModule().getToolMcp();
        List<AiAgentConfigTableVO.AgentModule.Skill> skills = requestParameter.getAiAgentConfigTableVO().getAgentModule().getSkills();

        if (Collections.isEmpty(models)) {
            log.error("❌ 模型是必备配置，请配置至少一个模型!");
            throw new Exception("❌ 模型是必备配置，请配置至少一个模型!");
        }

        if (toolMcp == null) {
            log.warn("⚠️ tool mcp服务未配置!");
        }

        if (Collections.isEmpty(skills)) {
            log.warn("⚠️ skill 工具服务未配置!");
        }

        // 2. 处理SpringAi框架装配
        if (Objects.equals(frameType, Constants.FrameType.SPRING_AI)) {

            // 2.1 可能配置多个ChatModel，model_id -> ChatModel
            HashMap<String, OpenAiChatModel> openAiChatModels = new HashMap<>();

            // 2.2 获取访问端点和api-key；动态客户端模型在装配与实际请求阶段强制应用 URL 策略与禁重定向 HTTP 客户端
            String appId = requestParameter.getAiAgentConfigTableVO().getAgentApp().getId();
            boolean dynamicClient = appId != null && appId.startsWith("DYN-");
            ModelUrlPolicy effectivePolicy = dynamicClient ? urlPolicy() : ModelUrlPolicy.forStaticOperatorConfig();

            AiApiArmoryNode.OpenAiEndpointConfig endpointConfig =
                    dynamicContext.getVal(DynamicContext.CONTEXT_KEY_OPEN_AI_API);
            String baseUrl = dynamicClient
                    ? effectivePolicy.validateAndNormalize(endpointConfig.baseUrl())
                    : endpointConfig.baseUrl();
            String apiKey = endpointConfig.apiKey();

            // 3. 装配多个model的配置
            for (var model : models) {
                // 3.1 检查必备参数 TODO 后续可以改为查询供应商默认模型
                if (StringUtil.isNullOrEmpty(model.getModelName())) {
                    log.info("❌ {} 的ChatModel装配错误，原因：{}", model.getModelId(), "模型名称错误");
                    continue;
                }

                // 3.2 Spring AI 2.0 OpenAiChatOptions 采用不可变 Builder 模式因此先把工具装配好
                ArrayList<ToolCallback> toolCallbacks = new ArrayList<>();
                armoryOpenAiChatOptionsTool(toolMcp, toolCallbacks);
                armoryOpenAiChatOptionsSkill(skills, toolCallbacks);

                OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .model(model.getModelName())
                        .toolCallbacks(toolCallbacks);

                // 3.3 装配模型采样参数
                AiAgentConfigTableVO.AgentModule.ChatModel.ChatModelConfig modelConfig = model.getModelConfig();
                armoryOpenAiChatOptionsConfig(modelConfig, optionsBuilder);

                // 4. 构建模型（注入禁重定向与连接期 DNS 校验的安全 HTTP 客户端）
                OpenAiChatOptions builtOptions = optionsBuilder.build();
                OpenAiChatModel openAiChatModel = buildSafeOpenAiChatModel(builtOptions, effectivePolicy);

                // 5. 放入map
                openAiChatModels.put(model.getModelId(), openAiChatModel);
                log.info("✅ {} 的ChatModel装配成功...", model.getModelId());
            }

            // 放入上下文
            dynamicContext.setVal(DynamicContext.CONTEXT_KEY_CHAT_MODELS, openAiChatModels);
        } else {
            throw new Exception("❌ 目前暂不支持其他框架!");
        }

        log.info("✅ ChatModel装配成功...");
        return router(requestParameter, dynamicContext);
    }

    @Override
    protected StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> getNextIfNoEndNode(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        return agentArmoryNode;
    }

    static OpenAiChatModel buildSafeOpenAiChatModel(OpenAiChatOptions options, ModelUrlPolicy policy) {
        Duration timeout = Objects.requireNonNullElse(options.getTimeout(), AbstractOpenAiOptions.DEFAULT_TIMEOUT);
        SafeOpenAiHttpClient httpClient = new SafeOpenAiHttpClient(policy, timeout);
        ClientOptions.Builder clientOptionsBuilder = ClientOptions.builder()
                .httpClient(httpClient)
                .baseUrl(options.getBaseUrl())
                .timeout(timeout)
                .maxRetries(options.getMaxRetries())
                .putHeader("User-Agent", "spring-ai-openai");
        if (options.getApiKey() != null && !options.getApiKey().isEmpty()) {
            clientOptionsBuilder.apiKey(options.getApiKey());
        } else {
            clientOptionsBuilder.credential(BearerTokenCredential.create("no-api-key"));
        }
        ClientOptions clientOptions = clientOptionsBuilder.build();
        return OpenAiChatModel.builder()
                .openAiClient(new OpenAIClientImpl(clientOptions))
                .openAiClientAsync(new OpenAIClientAsyncImpl(clientOptions))
                .options(options)
                .build();
    }

    private void armoryOpenAiChatOptionsSkill(List<AiAgentConfigTableVO.AgentModule.Skill> skills, List<ToolCallback> toolCallbacks) {
        if (Collections.isEmpty(skills)) {
            return;
        }

        List<ToolCallback> skillCallbacks = skillCreateService.buildToolCallbacks(skills);
        toolCallbacks.addAll(skillCallbacks);
    }

    @SuppressWarnings("all")
    private void armoryOpenAiChatOptionsTool(AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp,
                                             List<ToolCallback> targetCallbacks) {
        @Data
        @AllArgsConstructor
        class McpRegister {
            public List list;
            public Constants.ToolMcpCreateServiceType type;
        }

        if (toolMcp == null) {
            log.warn("⚠️ tool mcp 服务未配置!");
            return;
        }

        McpRegister[] registers = new McpRegister[]{
                new McpRegister(toolMcp.getSse(), Constants.ToolMcpCreateServiceType.SSE),
                new McpRegister(toolMcp.getStdio(), Constants.ToolMcpCreateServiceType.STDIO),
                new McpRegister(toolMcp.getStreamHttp(), Constants.ToolMcpCreateServiceType.STREAM_HTTP),
                new McpRegister(toolMcp.getLocal(), Constants.ToolMcpCreateServiceType.LOCAL),
        };

        for (var register : registers) {
            if (!Collections.isEmpty(register.getList())) {
                IToolMcpCreateService toolMcpService = defaultToolMcpCreateServiceFactory.getToolMcpService(register.getType());
                List<ToolCallback> toolCallbacks = toolMcpService.buildToolCallbacks(toolMcp);
                targetCallbacks.addAll(toolCallbacks);
            }
        }
    }

    private void armoryOpenAiChatOptionsConfig(AiAgentConfigTableVO.AgentModule.ChatModel.ChatModelConfig modelConfig,
                                               OpenAiChatOptions.Builder optionsBuilder) {
        if (modelConfig == null) {
            return;
        }
        if (modelConfig.getTemperature() != null) {
            optionsBuilder.temperature(modelConfig.getTemperature());
        }

        if (modelConfig.getTopP() != null) {
            optionsBuilder.topP(modelConfig.getTopP());
        }

        if (modelConfig.getMaxTokens() != null) {
            optionsBuilder.maxTokens(modelConfig.getMaxTokens());
        }
    }
}
