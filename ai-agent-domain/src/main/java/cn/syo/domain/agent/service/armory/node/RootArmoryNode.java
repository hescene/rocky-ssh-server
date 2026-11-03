package cn.syo.domain.agent.service.armory.node;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;

/**
 * @author syo
 * @description 根装配结点
 * @date 2026-10-17 20:36
 */
@Slf4j
@Service
public class RootArmoryNode extends AbstractArmorySupport {

    @Resource
    AiApiArmoryNode aiApiArmoryNode;

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("🛠 root 节点开始装配...");
        log.info("✅ root 节点装配成功...");
        return router(requestParameter, dynamicContext);
    }

    @Override
    protected StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> getNextIfNoEndNode(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        return aiApiArmoryNode;
    }
}
