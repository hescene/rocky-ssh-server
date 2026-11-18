package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.Strategy;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author syo
 * @description 抽奖策略 DAO
 * @date 2026-10-13 15:22
 */
@Mapper
public interface IStrategyDao {

    /**
     * 查询策略列表
     * @return 策略列表
     */
    List<Strategy> queryStrategyList();

    /**
     * 根据策略ID查询具体的策略
     * @param strategyId 策略ID
     * @return 具体的策略
     */
    Strategy queryStrategyById(@Param("strategy_id") Integer strategyId);
}
