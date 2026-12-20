package cn.syo.domain.agent.service.armory.node.workflow;

import cn.syo.domain.agent.service.armory.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.node.AgentWorkflowArmoryNode;
import cn.syo.types.common.Constants;
import com.google.adk.agents.BaseAgent;
import com.google.adk.agents.LoopAgent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * @author syo
 * @description 循环工作流Agent装配节点
 * @date 2026-10-19 16:04
 */
@Slf4j
@Service("loopAgentArmoryNode")
public class LoopAgentArmoryNode extends AbstractArmorySupport {

    @Resource
    AgentWorkflowArmoryNode agentWorkflowArmoryNode;

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        // 1. 获取当前要初始化的节点元信息
        AtomicInteger current = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_INIT_CURRENT);
        ArrayList<String> initSeq = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_INIT_SEQ);
        String agentWorkflowId = initSeq.get(current.get());
        HashMap<String, AiAgentConfigTableVO.AgentModule.AgentWorkflow> metaInfo = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_META_INFO_TABLE);
        AiAgentConfigTableVO.AgentModule.AgentWorkflow agentWorkflowMetaInfo = metaInfo.get(agentWorkflowId);
        String workflowType = agentWorkflowMetaInfo.getType();
        assert workflowType.equals(Constants.WorkFlowType.LOOP);
        log.info("🛠 开始装配AgentWorkflow：{}", agentWorkflowId);

        // 2. 查找subagent
        List<String> subAgentIds = agentWorkflowMetaInfo.getSubAgents();
        HashMap<String, BaseAgent> allAgents = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENTS);
        List<BaseAgent> subAgents = new ArrayList<>();
        for (var subagentId : subAgentIds) {
            if (!allAgents.containsKey(subagentId)) {
                throw new Exception(agentWorkflowId + "的子Agent装配失败");
            }
            subAgents.add(allAgents.get(subagentId));
        }

        LoopAgent loopAgent =
                LoopAgent.builder()
                        .name(agentWorkflowMetaInfo.getAgentWorkflowName())
                        .description(agentWorkflowMetaInfo.getDesc())
                        .subAgents(subAgents)
                        .maxIterations(agentWorkflowMetaInfo.getMaxIterations())
                        .build();

        // 将当前agent放入上下文
        allAgents.put(agentWorkflowId, loopAgent);

        // 放入Spring容器
        applicationContextVisitor.registerBean(agentWorkflowId, LoopAgent.class, loopAgent);

        log.info("✄1�7 装配AgentWorkflow：{}成功...", agentWorkflowId);
        return router(requestParameter, dynamicContext);
    }

    @Override
    protected StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> getNextIfNoEndNode(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        return agentWorkflowArmoryNode;
    }
}
