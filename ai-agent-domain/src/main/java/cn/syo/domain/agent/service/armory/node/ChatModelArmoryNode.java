package cn.syo.domain.agent.service.armory.node;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.matter.mcp.IToolMcpCreateService;
import cn.syo.domain.agent.service.armory.matter.mcp.factory.DefaultToolMcpCreateServiceFactory;
import cn.syo.domain.agent.service.armory.matter.skill.ISkillCreateService;
import cn.syo.types.common.Constants;
import io.jsonwebtoken.lang.Collections;
import io.netty.util.internal.StringUtil;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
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

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {

        log.info("🛠 ChatModelArmoryNode 节点开始装配...");

        // 1. 框架类型等必要参敄1�7
        String frameType = requestParameter.getAiAgentConfigTableVO().getAgentApp().getFrameType();
        List<AiAgentConfigTableVO.AgentModule.ChatModel> models = requestParameter.getAiAgentConfigTableVO().getAgentModule().getModels();
        AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp = requestParameter.getAiAgentConfigTableVO().getAgentModule().getToolMcp();
        List<AiAgentConfigTableVO.AgentModule.Skill> skills = requestParameter.getAiAgentConfigTableVO().getAgentModule().getSkills();

        if (Collections.isEmpty(models)) {
            log.error("❄1�7 模型是必备配置，请配置至少一个模垄1�7!");
            throw new Exception("❄1�7 模型是必备配置，请配置至少一个模垄1�7!");
        }

        if (toolMcp == null) {
            log.warn("⚠️ tool mcp服务未配置!");
        }

        if (Collections.isEmpty(skills)) {
            log.warn("⚠️ skill 工具服务未配置!");
        }

        // 2. 处理SpringAi框架装配
        if (Objects.equals(frameType, Constants.FrameType.SPRING_AI )) {

            HashMap<String, OpenAiChatModel> openAiChatModels = new HashMap<>();
            OpenAiApi openAiApi = (OpenAiApi) dynamicContext.getVal(DynamicContext.CONTEXT_KEY_OPEN_AI_API);

            // 装配多个model的配罄1�7
            for (var model : models) {
                // 棄1�7查必备参敄1�7 TODO 后续可以改为查询供应商默认模垄1�7
                if (StringUtil.isNullOrEmpty(model.getModelName())) {
                    log.info("❄1�7 {} 的ChatModel装配错误，原因：{}", model.getModelId(), "模型名称错误");
                    continue;
                }

                // 模型配置
                OpenAiChatOptions openAiChatOptions = new OpenAiChatOptions();
                openAiChatOptions.setModel(model.getModelName());

                ArrayList<ToolCallback> toolCallbacks = new ArrayList<>();
                openAiChatOptions.setToolCallbacks(toolCallbacks);

                // 装配工具
                armoryOpenAiChatOptionsTool(toolMcp, openAiChatOptions);

                // 装配Skill
                armoryOpenAiChatOptionsSkill(skills, openAiChatOptions);

                // 装配配置
                AiAgentConfigTableVO.AgentModule.ChatModel.ChatModelConfig modelConfig = model.getModelConfig();
                armoryOpenAiChatOptionsConfig(modelConfig, openAiChatOptions);

                // 构建模型
                OpenAiChatModel openAiChatModel = OpenAiChatModel.builder()
                        .openAiApi(openAiApi)
                        .defaultOptions(openAiChatOptions)
                        .build();

                // 放入map
                openAiChatModels.put(model.getModelId(), openAiChatModel);
                registerBean(model.getModelName(), OpenAiChatModel.class, openAiChatModel);
                log.info("✅ {} 的ChatModel装配成功...", model.getModelId());
            }

            // 放入上下文
            dynamicContext.setVal(DynamicContext.CONTEXT_KEY_CHAT_MODELS, openAiChatModels);
        }

        if (Objects.equals(frameType, Constants.FrameType.LANG_CHAIN )) {
            // TODO
        }

        log.info("✅ ChatModel装配成功...");
        return router(requestParameter, dynamicContext);
    }

    // 这里返回，初始装配完成
    @Override
    public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> get(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("\uD83D\uDD00 路由到下一个装配节点...");
        return defaultStrategyHandler;
    }

    private void armoryOpenAiChatOptionsSkill(List<AiAgentConfigTableVO.AgentModule.Skill> skills, OpenAiChatOptions openAiChatOptions) {
        if (Collections.isEmpty(skills)) {
            return ;
        }

        List<ToolCallback> toolCallbacks = skillCreateService.buildToolCallbacks(skills);
        openAiChatOptions.getToolCallbacks().addAll(toolCallbacks);
    }

    private void armoryOpenAiChatOptionsTool(AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp,
                                             OpenAiChatOptions openAiChatOptions) {
        @Data
        @AllArgsConstructor
        class McpRegister {
            public List list;
            public Constants.ToolMcpCreateServiceType type;
        }

        if (toolMcp == null) {
            log.warn("⚠️ tool mcp 服务未配罄1�7!");
            return ;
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
                openAiChatOptions.getToolCallbacks().addAll(toolCallbacks);
            }
        }
    }

    private void armoryOpenAiChatOptionsConfig(AiAgentConfigTableVO.AgentModule.ChatModel.ChatModelConfig modelConfig,
                                               OpenAiChatOptions openAiChatOptions) {
        if (!Objects.equals(null, modelConfig.getTemperature())) {
            openAiChatOptions.setTemperature(modelConfig.getTemperature());
        }

        if (!Objects.equals(null, modelConfig.getTopP())) {
            openAiChatOptions.setTopP(modelConfig.getTopP());
        }

        if (!Objects.equals(null, modelConfig.getMaxTokens())) {
            openAiChatOptions.setMaxTokens(modelConfig.getMaxTokens());
        }
    }
}
