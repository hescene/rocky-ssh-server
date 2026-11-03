package cn.syo.domain.agent.service.armory.node;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.types.common.Constants;
import com.google.adk.agents.BaseAgent;
import io.jsonwebtoken.lang.Collections;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * @author syo
 * @description 工作流装配节点
 * @date 2026-10-19 15:59
 */
@Slf4j
@Service
public class AgentWorkflowArmoryNode extends AbstractArmorySupport {

    @Resource
    RunnerArmoryNode runnerArmoryNode;

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {

        // 从AgentNode流转过来则需要初始化化一些内容，否则直接流转
        if (dynamicContext.isFirstVisitAgentWorkflowArmoryNode()) {
            log.info("🛠 AgentWorkflowArmoryNode节点开始装配...");

            // 1. 获取AgentWorkflow列表
            List<AiAgentConfigTableVO.AgentModule.AgentWorkflow> agentWorkflows = requestParameter.getAiAgentConfigTableVO().getAgentModule().getAgentWorkflows();
            HashMap<String, AiAgentConfigTableVO.AgentModule.AgentWorkflow> agentWorkflowMetaInfoTable = new HashMap<>();
            dynamicContext.setVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_INIT_CURRENT, new AtomicInteger(-1));

            if (Collections.isEmpty(agentWorkflows)) {
                return router(requestParameter, dynamicContext);
            }

            // 2. 创建两个map用于记录是否装配
            // agent work flow装配依赖列表，A 的装配可能依赖B,C,D等
            LinkedHashMap<String, List<String>> workflowDependencyTable = new LinkedHashMap<>();

            // 3. 目前已经初始化的单Agent
            HashMap<String, BaseAgent> agents = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENTS);

            // 4. 遍历填装两个表
            for (var agentWorkflow : agentWorkflows) {
                // 先设置源信息
                agentWorkflowMetaInfoTable.put(agentWorkflow.getAgentId(), agentWorkflow);

                ArrayList<String> dependencies = new ArrayList<>(agentWorkflow.getSubAgents());

                // 移除目前已经初始化的单Agent
                dependencies.removeIf(agents::containsKey);
                workflowDependencyTable.put(agentWorkflow.getAgentId(), dependencies);
            }

            // 5. 构建初始化顺序和循环依赖分析
            ArrayList<String> initSeq =  buildAgentWorkflowsInitSeq(workflowDependencyTable);

            // 6. 存入上下文
            dynamicContext.setVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_INIT_SEQ, initSeq);
            dynamicContext.setVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_META_INFO_TABLE, agentWorkflowMetaInfoTable);
            dynamicContext.setFirstVisitAgentWorkflowArmoryNode(false);
            log.info("✅ AgentWorkflowArmoryNode节点装配成功...");

        }

        return router(requestParameter, dynamicContext);
    }

    private ArrayList<String> buildAgentWorkflowsInitSeq(LinkedHashMap<String, List<String>> workflowDependencyTable) throws Exception {
        // 1. 结果列表
        ArrayList<String> result = new ArrayList<>();

        // 2. 用于剪枝
        HashSet<String> isInList = new HashSet<>();

        // 3. 最大循环步骤，否则循环依赖
        int size = workflowDependencyTable.size();

        for (int i = 0; i < size; ++i) {
            // 提前退出循环
            if (result.size() == size) {
                break;
            }
            for (Map.Entry<String, List<String>> entry : workflowDependencyTable.entrySet()) {
                String key = entry.getKey();
                List<String> value = entry.getValue();
                // 已经初始化了的删除
                if (isInList.contains(key)) {
                    continue;
                }

                // 未初始化且满足依赖条件则加入列表
                if (!isInList.contains(key) && (value.isEmpty() || result.containsAll(value))) {
                    result.add(key);
                    isInList.add(key);
                }
            }
        }

        // 循环完成都没完全初始化则存在循环依赖
        if (result.size() != size) {
            throw new Exception("AgentWorkflow循环依赖异常...");
        }

        return result;
    }

    @Override
    protected StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> getNextIfNoEndNode(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        // 1. 当前节点增加1
        ArrayList<String> initSeq = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_INIT_SEQ);
        AtomicInteger current = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_INIT_CURRENT);
        int currentVal = current.incrementAndGet();

        // 2. 判断是否超过范围
        if (Collections.isEmpty(initSeq) || currentVal >= initSeq.size()) {
            return runnerArmoryNode;
        }

        // 2. 获取对应的AgentId
        String agentWorkflowId = initSeq.get(current.get());

        // 3. 获取类型
        HashMap<String, AiAgentConfigTableVO.AgentModule.AgentWorkflow> metaInfo = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENT_WORKFLOW_META_INFO_TABLE);
        String workflowType = metaInfo.get(agentWorkflowId).getType();

        log.info("\uD83D\uDD00 路由到下一个装配节点...");
        return switch (workflowType) {
            case (Constants.WorkFlowType.SEQUENTIAL) -> applicationContextVisitor.getBean("sequentialAgentArmoryNode");
            case (Constants.WorkFlowType.Parallel) -> applicationContextVisitor.getBean("parallelAgentArmoryNode");
            case (Constants.WorkFlowType.LOOP) -> applicationContextVisitor.getBean("loopAgentArmoryNode");
            default -> runnerArmoryNode;
        };
    }
}