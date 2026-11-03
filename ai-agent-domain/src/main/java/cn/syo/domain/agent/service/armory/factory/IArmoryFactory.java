package cn.syo.domain.agent.service.armory.factory;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import java.util.List;

/**
 * @author syo
 * @description 装配工厂用于确定起始节点
 * @date 2026-10-29 02:34
 */
public interface IArmoryFactory {
    /**
     * @return 装配起始节点
     */
    StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> startArmoryHandler();
}
