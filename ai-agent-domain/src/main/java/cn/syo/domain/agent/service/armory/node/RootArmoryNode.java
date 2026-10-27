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

    /**
     * @param requestParameter 装配请求参数
     * @param dynamicContext   动态上下文
     * @return 如果不需要继续路由则返回结果，否则路由到下一个节点
     * @throws Exception 异常
     */
    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("🛠 root 节点开始装配...");
        log.info("✅ root 节点装配成功...");
        return router(requestParameter, dynamicContext);
    }

    /**
     * @param requestParameter 装配请求参数
     * @param dynamicContext   上下文
     * @return 下一个装配节点
     * @throws Exception 异常
     */
    @Override
    public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> get(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("🔀 路由到下一个装配节点...");
        return aiApiArmoryNode;
    }
}
