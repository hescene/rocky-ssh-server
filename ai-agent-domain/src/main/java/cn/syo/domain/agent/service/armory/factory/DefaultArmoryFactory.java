package cn.syo.domain.agent.service.armory.factory;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.node.ChatModelArmoryNode;
import cn.syo.domain.agent.service.armory.node.RootArmoryNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import java.util.List;

/**
 * @author syo
 * @description 默认装配工厂提供根节点
 * @date 2026-10-21 21:51
 */
@Slf4j
@Component
@SuppressWarnings("all")
public class DefaultArmoryFactory implements IArmoryFactory{

    @Resource
    private ApplicationContext applicationContext;

    @Resource
    private RootArmoryNode rootArmoryNode;

    private static Class endArmoryClass = null;

    public AiAgentRegisterVO getRegisteredAiAgent(String registeredVoName) {
        try {
            return applicationContext.getBean(registeredVoName, AiAgentRegisterVO.class);
        } catch (Exception e) {
            log.error("❌ 未在Spring容器中获取注册的Agent Bean {}", registeredVoName);
            return null;
        }
    }

    static public Class<ChatModelArmoryNode> endArmoryHandler() {
        return endArmoryClass;
    }

    static public void setEndArmoryClass(Class endArmoryClazz) {
        endArmoryClass = endArmoryClazz;
    }

    @Override
    public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> startArmoryHandler() {
        return rootArmoryNode;
    }
}
