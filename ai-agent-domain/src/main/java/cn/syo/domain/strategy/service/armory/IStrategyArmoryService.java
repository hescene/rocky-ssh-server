package cn.syo.domain.strategy.service.armory;

/**
 * @author syo
 * @description 策略装配兵工厂接口，用于初始化每个策略的概率分布表
 * @date 2026-10-14 18:28
 */
public interface IStrategyArmoryService {

    /**
     * 装配策略对应的奖品概率分配表
     * @param strategyId 策略Id
     * @return 装配结果（true-成功，false-失败）
     */
    boolean assembleLotteryStrategy(Integer strategyId);

}
