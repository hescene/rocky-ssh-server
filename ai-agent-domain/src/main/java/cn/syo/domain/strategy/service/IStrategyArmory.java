package cn.syo.domain.strategy.service;

/**
 * @author syo
 * @description 策略装配兵工厂接口，用于初始化每个策略的概率分布表
 * @date 2026-10-14 18:28
 */
public interface IStrategyArmory {

    /**
     * 装配策略对应的奖品概率分配表
     * @param strategyId 策略Id
     * @return 装配结果（true-成功，false-失败）
     */
    boolean assembleLotteryStrategy(Integer strategyId);

    /**
     * 在策略对应的奖品中随机抽奖
     * @param strategyId 策略Id
     * @return 抽中的奖品Id
     */
    Integer getRandomAwardId(Integer strategyId);
}
