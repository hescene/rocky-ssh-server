package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.StrategyAward;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author syo
 * @description 抽奖策略奖品明细配置 DAO
 * @date 2026-10-13 15:23
 */
@Mapper
public interface IStrategyAwardDao {

    /**
     * 查询所有抽奖策略奖品明细表条目
     * @return 抽奖策略奖品明细表所有明细
     */
    List<StrategyAward> queryStrategyAwardList();

    /**
     * 根据策略Id查询抽奖策略奖品明细表条目
     * @param strategyId 策略Id
     * @return 策略对应的策略奖品列表
     */
    List<StrategyAward> queryStrategyAwardListByStrategyId(Integer strategyId);

    /**
     * @param strategyId 策略ID
     * @param awardId 奖品ID
     * @return 策略奖品规则模型
     */
    String queryStrategyAwardRuleModels(@Param("strategy_id") Integer strategyId, @Param("award_id") Integer awardId);
}
