package cn.syo.domain.strategy.service.rule.tree.lines;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.service.rule.tree.RuleLine;
import cn.syo.domain.strategy.service.rule.tree.factory.RuleTreeFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @author syo
 * @description 从stock_dec 到 luck_award的线
 * @date 2026-12-05 10:07
 */
@Component
@Slf4j
public class StockDecToLuckAwardLine extends RuleLine<RuleTreeFactory.RuleMatter, RuleActionEntity<RuleActionEntity.RaffleCenterEntity>> {

    @Override
    public boolean decide(RuleActionEntity<RuleActionEntity.RaffleCenterEntity> conditionMatter) {
        return !RuleLogicCheckTypeVO.ALLOW.getCode().equals(conditionMatter.getCode());
    }
}
