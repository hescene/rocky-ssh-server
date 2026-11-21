package cn.syo.domain.strategy.repository;


import cn.syo.domain.strategy.model.entity.StrategyAwardEntity;
import cn.syo.domain.strategy.model.entity.StrategyEntity;
import cn.syo.domain.strategy.model.vo.StrategyAwardRuleModels;

import java.util.List;
import java.util.Map;
import java.util.Set;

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
     * 根据策略ID和奖品ID查询策略奖品规则模型
     * @param strategyId 策略ID
     * @param awardId 奖品ID
     * @return 策略奖品规则模型
     */
    StrategyAwardRuleModels queryStrategyAwardRuleModels(Integer strategyId, Integer awardId);

    /**
     * 将策略对应的奖品速查表存放至Redis
     * @param strategyId 策略Id
     * @param ruleKey 策略规则Key
     * @param numRange 随机数的取值有效范围 [0, numRange]
     * @param table 策略对应的抽奖表
     * @return 存储结果（true-成功，false-失败）
     */
    boolean storeStrategyAwardSearchTableToRedis(Integer strategyId, String ruleKey, Integer numRange, Map<Integer, Integer> table);

    /**
     * 获取策略抽奖时最大的随机数
     * @param strategyId 策略Id
     * @return 策略抽奖时最大随机数
     */
    Integer getStrategyNumRange(Integer strategyId);

    /**
     * 获取策略在该规则Key下的随机值范围
     * @param strategyId 策略ID
     * @param ruleKey 规则Key
     * @return 该策略在该规则Key下的随机值范围
     */
    Integer getStrategyNumRange(Integer strategyId, String ruleKey);

    /**
     * @param strategyId 策略ID
     * @param ruleKey 规则Key
     * @param randomNum 随机数
     * @return 抽奖
     */
    Integer getStrategyAwardIdFromRedisAssembleTable(Integer strategyId, String ruleKey, int randomNum);

    /**
     * 查询策略规则权重列表
     * @param strategyId 策略ID
     * @return 查询策略规则权重
     */
    Map<String, Set<String>> queryStrategyRuleWeights(Integer strategyId);

    /**
     * 查询策略的规则模型列表
     * @param strategyId 策略ID
     * @return 查询策略的规则模型
     */
    List<String> queryStrategyRuleModels(Integer strategyId);

    /**
     * 查询策略黑名单规则
     * @param strategyId 策略ID
     * @param awardId 奖品ID（如果是策略规则，也就是抽奖前置过滤则无需这个字段）
     * @param ruleModel 规则模型
     * @return 规则字符串（需要后续字符串处理）
     */
    String queryStrategyAwardRuleValue(Integer strategyId, Integer awardId, String ruleModel);

    /**
     * 根据策略ID查询策略实体
     * @param strategyId 策略ID
     * @return 策略实体
     */
    StrategyEntity queryStrategyEntityByStrategyId(Integer strategyId);
}
