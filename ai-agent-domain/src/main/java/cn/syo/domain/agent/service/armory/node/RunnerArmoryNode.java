package cn.syo.domain.agent.service.armory.node;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.chat.DropPartialSessionService;
import cn.syo.types.common.Constants;
import com.google.adk.agents.BaseAgent;
import com.google.adk.artifacts.InMemoryArtifactService;
import com.google.adk.memory.InMemoryMemoryService;
import com.google.adk.plugins.BasePlugin;
import com.google.adk.runner.Runner;
import com.google.adk.sessions.BaseSessionService;
import com.google.adk.sessions.InMemorySessionService;
import io.jsonwebtoken.lang.Collections;
import io.netty.util.internal.StringUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * @author syo
 * @description Runner节点装配
 * @date 2026-10-20 02:32
 */
@Slf4j
@Service
public class RunnerArmoryNode extends AbstractArmorySupport {

    // 本质是一个new InMemorySessionService()来自SessionStoreConfig
    @Resource
    private  BaseSessionService agentSessionService;

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {

        log.info("🛠 RunnerArmoryNode节点弄开始装配...");

        // 1. 先获取组装策畄1�7
        String armoryStrategy = requestParameter.getAiAgentConfigTableVO().getAgentModule().getRunnerConfig().getArmoryStrategy();

        String appName = requestParameter.getAiAgentConfigTableVO().getAgentApp().getName();
        String appAgentId = requestParameter.getAiAgentConfigTableVO().getAgentApp().getId();

        List<AiAgentConfigTableVO.AgentModule.AgentWorkflow> agentWorkflows = requestParameter.getAiAgentConfigTableVO().getAgentModule().getAgentWorkflows();
        List<AiAgentConfigTableVO.AgentModule.Agent> agents = requestParameter.getAiAgentConfigTableVO().getAgentModule().getAgents();
        List<String> pluginNames = requestParameter.getAiAgentConfigTableVO().getAgentModule().getRunnerConfig().getPlugins();

        List<AiAgentRegisterVO> result = new ArrayList<>();
        List<BasePlugin> plugins = new ArrayList<>();

        for (var pluginName : pluginNames) {
            BasePlugin plugin = applicationContextVisitor.getBean(pluginName);
            plugins.add(plugin);
        }

        if (armoryStrategy.equals(Constants.ArmoryStrategy.MAIN)) {
            log.info("ℹ️ RunnerArmoryNode节点装配模式为：main...");

            String mainAgentId = requestParameter.getAiAgentConfigTableVO().getAgentModule().getRunnerConfig().getMain();
            if (StringUtil.isNullOrEmpty(mainAgentId)) {
                throw new Exception("❌ 装配Agent失败...");
            }

            // 如果都为null都匹配不到Agent
            if (Collections.isEmpty(agents) && Collections.isEmpty(agentWorkflows)) {
                throw new Exception("❌ 无成功装配Agent...");
            }

            if (agents.stream().noneMatch(x -> x.getAgentId().equals(mainAgentId)) &&
                    agentWorkflows.stream().noneMatch(x -> x.getAgentId().equals(mainAgentId))) {
                throw new Exception("❌ 未匹配到main对应的Agent...");
            }

            String agentName = null;
            String agentDesc = null;

            boolean agentNameExist = !Collections.isEmpty(agents) &&
                    agents.stream().anyMatch(x -> x.getAgentId().equals(mainAgentId));

            // 优先匹配纯agent
            if (agentNameExist) {
                agentName = agents.stream().filter(x -> x.getAgentId().equals(mainAgentId)).findFirst().get().getAgentName();
                agentDesc = agents.stream().filter(x -> x.getAgentId().equals(mainAgentId)).findFirst().get().getDesc();
            }

            boolean agentWorkflowNameExist = !Collections.isEmpty(agentWorkflows) &&
                    agentWorkflows.stream().anyMatch(x -> x.getAgentId().equals(mainAgentId));

            // 否则匹配workflow
            if (agentName == null && agentWorkflowNameExist) {
                agentName = agentWorkflows.stream().filter(x -> x.getAgentId().equals(mainAgentId)).findFirst().get().getAgentWorkflowName();
                agentDesc = agentWorkflows.stream().filter(x -> x.getAgentId().equals(mainAgentId)).findFirst().get().getDesc();
            }

            // 获取Agent
            HashMap<String, BaseAgent> allAgents =  dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENTS);
            BaseAgent baseAgent = allAgents.get(mainAgentId);

            // 获取Runner
            // appName = appName + "-" + agentName
            Runner runner = createRunner(baseAgent, appName + "-" + agentName, plugins);

            // 容器中注册的是AppId + AgentId
            AiAgentRegisterVO aiAgentRegisterVO = AiAgentRegisterVO.builder()
                    .appName(appName + "-" + agentName)
                    .agentId(appAgentId + "-" + mainAgentId)
                    .agentName(agentName)
                    .agentDesc(agentDesc)
                    .runner(runner)
                    .build();

            // 注册d到 Spring 容器
            applicationContextVisitor.registerBean(appAgentId + "-" + mainAgentId, AiAgentRegisterVO.class, aiAgentRegisterVO);

            log.info("成功 RunnerArmoryNode成功装配App Main Agent：{}", appAgentId + "-" + mainAgentId);
            result.add(aiAgentRegisterVO);

        } else if (armoryStrategy.equals(Constants.ArmoryStrategy.ALL)) {
            // 1. 获取扄1�7有的Agent
            HashMap<String, BaseAgent> allAgents = dynamicContext.getVal(DynamicContext.CONTEXT_KEY_AGENTS);

            // 2. 对于每个Agent都有运行空间
            allAgents.forEach((agentId, agent) -> {

                String agentName = null;
                String agentDesc = null;

                boolean agentNameExist =  !Collections.isEmpty(agents) &&
                        agents.stream().anyMatch(x -> x.getAgentId().equals(agentId));

                // 优先匹配纯agent
                if (agentNameExist) {
                    agentName = agents.stream().filter(x -> x.getAgentId().equals(agentId)).findFirst().get().getAgentName();
                    agentDesc = agents.stream().filter(x -> x.getAgentId().equals(agentId)).findFirst().get().getDesc();
                }

                boolean agentWorkflowNameExist = !Collections.isEmpty(agentWorkflows) &&
                        agentWorkflows.stream().anyMatch(x -> x.getAgentId().equals(agentId));

                // 否则匹配workflow
                if (agentName == null && agentWorkflowNameExist) {
                    agentName = agentWorkflows.stream().filter(x -> x.getAgentId().equals(agentId)).findFirst().get().getAgentWorkflowName();
                    agentDesc = agentWorkflows.stream().filter(x -> x.getAgentId().equals(agentId)).findFirst().get().getDesc();
                }

                // 获取Runner
                // appName = appName + "-" + agentName
                Runner runner = createRunner(agent, appName + "-" + agentName, plugins);

                // 容器中注册的是AppId + AgentId
                AiAgentRegisterVO aiAgentRegisterVO = AiAgentRegisterVO.builder()
                        .appName(appName + "-" + agentName)
                        .agentId(appAgentId + "-" + agentId)
                        .agentName(agentName)
                        .agentDesc(agentDesc)
                        .runner(runner)
                        .build();

                // 注册Runner到 Spring 容器
                applicationContextVisitor.registerBean(appAgentId + "-" + agentId, AiAgentRegisterVO.class, aiAgentRegisterVO);
                result.add(aiAgentRegisterVO);
                log.info("✅ RunnerArmoryNode成功装配App Agent：{}", appAgentId + "-" + agentId);
            });
        }
        log.info("✅ RunnerArmoryNode节点成功装配...");
        return result;
    }

    /**
     * 构建Runner；用 DropPartialSessionService 包一层，避免流式 partial 事件写进会话历史
     */
    public Runner createRunner(BaseAgent agent, String appName, List<BasePlugin> plugins) {
        return new Runner(
                agent,
                appName,
                new InMemoryArtifactService(),
                new DropPartialSessionService(agentSessionService),
                new InMemoryMemoryService(),
                plugins);
    }

    @Override
    protected StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> getNextIfNoEndNode(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        return defaultStrategyHandler;
    }
}
