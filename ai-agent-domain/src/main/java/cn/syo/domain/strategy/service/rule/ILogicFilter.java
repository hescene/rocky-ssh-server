package cn.syo.domain.strategy.service.rule;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.entity.RuleMatterEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;

/**
 * @author syo
 * @description 抽奖策略规则过滤器接口
 * @date 2026-11-18 22:17
 */
public interface ILogicFilter<T extends RuleActionEntity.RaffleEntity> {
    /**
     * 过滤接口
     * @param ruleMatterEntity 过滤必备物料
     * @return 过滤器过滤结果（继续执行后续过滤器还是结束被接管）
     */
    RuleActionEntity<T> filter(RuleMatterEntity ruleMatterEntity);
}
