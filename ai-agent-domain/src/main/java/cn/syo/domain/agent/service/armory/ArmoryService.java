package cn.syo.domain.agent.service.armory;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.IArmoryService;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;

/**
 * @author syo
 * @description 装配服务
 * @date 2026-10-17 20:45
 */
@Slf4j
@Service
public class ArmoryService implements IArmoryService {

    @Resource
    DefaultArmoryFactory defaultArmoryFactory;

    @Override
    public void acceptArmoryAgents(List<AiAgentConfigTableVO> agentTables) {
        log.info("🚀 弄1�7始装配所有Agent App...");
        for (var agentTable : agentTables) {
            log.info("🚀 弄1�7始装配Agent App：{}", agentTable.getAgentApp().getName());

            // 单个Agent App组装失败不影响其他Agent App继续组装
            try {
                StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> handler =
                        defaultArmoryFactory.armoryStrategyHandler();
                handler.apply(ArmoryCommandEntity.builder().aiAgentConfigTableVO(agentTable).build(), new DynamicContext());
            } catch (Exception e) {
                log.error("❄1�7 装配Agent App：{}失败, 失败原因: {}", agentTable.getAgentApp().getName(), e.getMessage());
                continue;
            }
            log.info("✄1�7 装配Agent App：{}成功...", agentTable.getAgentApp().getName());
        }
    }
}