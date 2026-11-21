package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.StrategyAwardRule;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author syo
 * @description 策略奖品规则 DAO
 * @date 2026-10-13 15:25
 */
@Mapper
public interface IStrategyAwardRuleDao {
    /**
     * 查询策略奖品规则详情列表
     * @return 策略奖品规则详情列表
     */
    List<StrategyAwardRule> queryStrategyAwardRuleList();

    /**
     * 查询策略奖品权重规则详情
     * @param strategyId 策略ID
     * @return 策略奖品权重规则
     */
    StrategyAwardRule queryStrategyAwardWeightRuleById(@Param("strategy_id") Integer strategyId);

    /**
     * 查询策略黑名单规则
     * @param strategyId 策略ID
     * @param awardId 奖品ID（如果是策略规则，也就是抽奖前置过滤则无需这个字段）
     * @param ruleModel 规则模型
     * @return 规则字符串（需要后续字符串处理）
     */
    String queryStrategyAwardRuleValue(@Param("strategy_id") Integer strategyId, @Param("award_id") Integer awardId, @Param("rule_model") String ruleModel);
}
