package cn.syo.domain.strategy.repository;


import cn.syo.domain.strategy.model.StrategyAwardEntity;

import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description 策略领域仓储接口（实现在infra模块）
 * @date 2026-10-14 18:40
 */
public interface IStrategyRepository {
    /**
     * 根据策略Id查询策略奖品实体
     * @param strategyId 策略Id
     * @return 策略奖品实体列表
     */
    List<StrategyAwardEntity> queryStrategyAwardListByStrategyId(Integer strategyId);

    /**
     * 将策略对应的奖品速查表存放至Redis
     * @param strategyId 策略Id
     * @param numRange 随机数的取值有效范围 [0, numRange]
     * @param table 策略对应的抽奖表
     * @return 存储结果（true-成功，false-失败）
     */
    boolean storeStrategyAwardSearchTableToRedis(Integer strategyId, Integer numRange, Map<Integer, Integer> table);

    /**
     * 获取策略抽奖时最大的随机数
     * @param strategyId 策略Id
     * @return 策略抽奖时最大随机数
     */
    Integer getStrategyNumRange(Integer strategyId);

    /**
     * 从Redis中获取策略对应的奖品Id
     * @param strategyId 策略Id
     * @param randomNum 随机数用于查询奖品Id
     * @return 奖品Id
     */
    Integer getStrategyAwardIdFromRedisAssembleTable(Integer strategyId, int randomNum);
}
