package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.Strategy;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * @author syo
 * @description 抽奖策略 DAO
 * @date 2026-10-13 15:22
 */
@Mapper
public interface IStrategyDao {
    // 查询抽奖策略列表
    List<Strategy> queryStrategyList();
}
