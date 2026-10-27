package cn.syo.domain.agent.service.armory.node;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.matter.patch.MySpringAI;
import cn.syo.domain.agent.service.workspace.WorkspaceBeforeModelCallback;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import cn.syo.types.common.Constants;
import com.google.adk.agents.BaseAgent;
import com.google.adk.agents.LlmAgent;
import io.jsonwebtoken.lang.Collections;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description Agent装配节点
 * @date 2026-10-19 00:13
 */
@Slf4j
@Service
public class AgentArmoryNode extends AbstractArmorySupport {

    @Resource
    AgentWorkflowArmoryNode agentWorkflowArmoryNode;

    @Resource
    WorkspaceRegistry workspaceRegistry;

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("🛠 AgentArmoryNode节点弄1�7始装酄1�7...");

        // 1. 获取agents的配罄1�7
        List<AiAgentConfigTableVO.AgentModule.Agent> agentConfigs = requestParameter.getAiAgentConfigTableVO().getAgentModule().getAgents();
        String frameType = requestParameter.getAiAgentConfigTableVO().getAgentApp().getFrameType();

        if (Collections.isEmpty(agentConfigs)) {
            throw new Exception("无Agent可以进行装配，请至少配置丄1�7个基硄1�7Agent!");
        }

        // 2. 如果是SpringAi框架
        if (frameType.equals(Constants.FrameType.SPRING_AI)) {
            HashMap<String, BaseAgent> agents = new HashMap<>();

            // 获取模型
            Map<String, OpenAiChatModel> models =
                    dynamicContext.getVal(DynamicContext.CONTEXT_KEY_CHAT_MODELS);

            for (var agentConfig : agentConfigs) {
                LlmAgent llmAgent = LlmAgent.builder()
                        .model(new MySpringAI(models.get(agentConfig.getAgentModelId())))
                        .name(agentConfig.getAgentName())
                        .description(agentConfig.getDesc())
                        .instruction(agentConfig.getInstruction())
                        .outputKey(agentConfig.getOutputKey())
                        .beforeModelCallback(new WorkspaceBeforeModelCallback(workspaceRegistry))
                        .build();
                agents.put(agentConfig.getAgentId(), llmAgent);
            }

            dynamicContext.setVal(DynamicContext.CONTEXT_KEY_AGENTS, agents);
        }

        // 3. 其他框架 TODO
        log.info("✄1�7 AgentArmoryNode节点装配成功...");
        return router(requestParameter, dynamicContext);
    }

    @Override
    public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> get(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("\uD83D\uDD00 路由到下丄1�7个装配节炄1�7...");
        return agentWorkflowArmoryNode;
    }
}
