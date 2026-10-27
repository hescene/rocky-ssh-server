package cn.syo.domain.agent.service.armory.factory;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.node.RootArmoryNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.util.List;

/**
 * @author syo
 * @description 默认装配工厂提供根节点
 * @date 2026-10-21 21:51
 */
@Slf4j
@Component
public class DefaultArmoryFactory {
    @Resource
    private RootArmoryNode rootNode;

    @Resource
    private ApplicationContext applicationContext;

    public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> armoryStrategyHandler() {
        return rootNode;
    }

    public AiAgentRegisterVO getRegisteredAiAgent(String agentAppId, String agentId) {
        String agentBeanName = agentAppId + "-" + agentId;
        try {
            return applicationContext.getBean(agentBeanName, AiAgentRegisterVO.class);
        } catch (Exception e) {
            log.error("❌ 未在Spring容器中获取注册的Agent, appId: {}, agentId: {}", agentAppId, agentId);
            return null;
        }
    }
}
