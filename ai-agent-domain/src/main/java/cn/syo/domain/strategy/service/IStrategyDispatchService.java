package cn.syo.domain.strategy.service;

import cn.syo.types.common.Constants;

/**
 * @author syo
 * @description 抽奖调度接口
 * @date 2026-11-17 20:14
 */
public interface IStrategyDispatchService {

    /**
     * 根据策略ID的整体rule_model进行抽奖
     * @param strategyId 策略ID
     * @return 抽奖结果AwardId
     */
    Integer getRandomAwardId(Integer strategyId);


    /**
     * 根据策略具体的规则进行抽奖
     * @param strategyId 策略ID
     * @param ruleKey 具体规则Key
     * @return 奖品ID
     */
    Integer getRandomAwardId(Integer strategyId, String ruleKey);
}
