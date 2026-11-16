package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.StrategyAwardRule;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * @author syo
 * @description 策略奖品规则 DAO
 * @date 2026-10-13 15:25
 */
@Mapper
public interface IStrategyAwardRuleDao {
    List<StrategyAwardRule> queryStrategyAwardRuleList();
}
