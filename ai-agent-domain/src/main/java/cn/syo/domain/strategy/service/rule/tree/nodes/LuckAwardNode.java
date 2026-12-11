package cn.syo.domain.strategy.service.rule.tree.nodes;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.service.rule.tree.RuleNode;
import cn.syo.domain.strategy.service.rule.tree.factory.RuleTreeFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;


/**
 * @author syo
 * @description 幸运奖节点
 * @date 2026-12-05 10:04
 */
@Component
@Slf4j
public class LuckAwardNode extends RuleNode<RuleTreeFactory.RuleMatter, RuleActionEntity<RuleActionEntity.RaffleCenterEntity>> {

    @Override
    public RuleActionEntity<RuleActionEntity.RaffleCenterEntity> execute(RuleTreeFactory.RuleMatter matter) {
        // 模拟返回兜底奖品
        Integer strategyId = matter.getStrategyId();
        Integer awardId = 101;
        return allow(strategyId, awardId);
    }

    private RuleActionEntity<RuleActionEntity.RaffleCenterEntity> allow(Integer strategyId, Integer awardId) {
        return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                .data(RuleActionEntity.RaffleCenterEntity.builder().strategyId(strategyId).awardId(awardId).build()).build();
    }
}
