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
}
