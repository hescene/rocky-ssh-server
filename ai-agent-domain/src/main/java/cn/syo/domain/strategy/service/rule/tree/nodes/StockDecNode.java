package cn.syo.domain.strategy.service.rule.tree.nodes;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.service.rule.tree.RuleNode;
import cn.syo.domain.strategy.service.rule.tree.factory.RuleTreeFactory;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @author syo
 * @description 库存扣减节点
 * @date 2026-12-05 10:03
 */
@Component
@Slf4j
public class StockDecNode extends RuleNode<RuleTreeFactory.RuleMatter, RuleActionEntity<RuleActionEntity.RaffleCenterEntity>> {

    /** 模拟售罄奖品；为 null 时所有奖品库存充足 */
    @Getter
    @Setter
    private Integer soldOutAwardId;

    @Override
    public RuleActionEntity<RuleActionEntity.RaffleCenterEntity> execute(RuleTreeFactory.RuleMatter matter) {
        Long userId = matter.getUserId();
        Integer strategyId = matter.getStrategyId();
        Integer awardId = matter.getAwardId();

        log.info("🔔 库存校验 userId:{}, strategyId:{}, awardId:{}", userId, strategyId, awardId);

        // 模拟库存不足
        if (soldOutAwardId != null && soldOutAwardId.equals(awardId)) {
            return takeOver(strategyId);
        }

        // 模拟库存充足
        return allow(strategyId, awardId);
    }

    private RuleActionEntity<RuleActionEntity.RaffleCenterEntity> takeOver(Integer strategyId) {
        return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                .code(RuleLogicCheckTypeVO.TAKE_OVER.getCode())
                .info(RuleLogicCheckTypeVO.TAKE_OVER.getInfo())
                .data(RuleActionEntity.RaffleCenterEntity.builder().strategyId(strategyId).awardId(null).build()).build();
    }

    private RuleActionEntity<RuleActionEntity.RaffleCenterEntity> allow(Integer strategyId, Integer awardId) {
        return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                .data(RuleActionEntity.RaffleCenterEntity.builder().strategyId(strategyId).awardId(awardId).build()).build();
    }
}
