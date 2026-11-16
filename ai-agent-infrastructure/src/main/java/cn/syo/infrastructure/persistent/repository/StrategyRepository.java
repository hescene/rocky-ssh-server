package cn.syo.infrastructure.persistent.repository;

import cn.syo.domain.strategy.model.StrategyAwardEntity;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.infrastructure.persistent.dao.IStrategyAwardDao;
import cn.syo.infrastructure.persistent.po.StrategyAward;
import cn.syo.infrastructure.persistent.redis.IRedisService;
import cn.syo.types.common.Constants;
import org.springframework.stereotype.Repository;
import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description 抽奖策略领域仓储服务实现
 * @date 2026-10-14 18:51
 */
@Repository
public class StrategyRepository implements IStrategyRepository {

    @Resource
    IStrategyAwardDao strategyAwardDao;

    @Resource
    IRedisService redisService;

    @Override
    public List<StrategyAwardEntity> queryStrategyAwardListByStrategyId(Integer strategyId) {
        // 1. 优先从缓存中读取
        String cacheKey = Constants.RedisKey.STRATEGY_AWARD_KEY + strategyId;
        List<StrategyAwardEntity> strategyAwardEntityList = redisService.getValue(cacheKey);
        if (strategyAwardEntityList != null && !strategyAwardEntityList.isEmpty()) {
            return strategyAwardEntityList;
        }

        // 2. 缓存位命中则查询数据库并更新缓存
        List<StrategyAward> strategyAwardList = strategyAwardDao.queryStrategyAwardListByStrategyId(strategyId);
        strategyAwardEntityList = new ArrayList<>(strategyAwardList.size());

        for (StrategyAward strategyAward : strategyAwardList) {
            StrategyAwardEntity strategyAwardEntity = StrategyAwardEntity.builder()
                        .strategyId(strategyAward.getStrategyId())
                        .awardId(strategyAward.getAwardId())
                        .awardCount(strategyAward.getAwardCount())
                        .awardCountSurplus(strategyAward.getAwardCountSurplus())
                        .awardRate(strategyAward.getAwardRate())
                        .build();
            strategyAwardEntityList.add(strategyAwardEntity);
        }

        redisService.setValue(cacheKey, strategyAwardEntityList);
        return strategyAwardEntityList;
    }

    @Override
    public boolean storeStrategyAwardSearchTableToRedis(Integer strategyId, Integer numRange, Map<Integer, Integer> table) {
        // 1. 存储抽奖策略范围值，如10000，用于生成1000以内的随机数
        redisService.setValue(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY + strategyId, numRange);

        // 2. 存储概率查找表
        Map<Integer, Integer> cacheRateTable = redisService.getMap(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY + strategyId);
        cacheRateTable.putAll(table);

        return true;
    }

    @Override
    public Integer getStrategyNumRange(Integer strategyId) {
        return redisService.getValue(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY + strategyId);
    }

    @Override
    public Integer getStrategyAwardIdFromRedisAssembleTable(Integer strategyId, int randomNum) {
        return (Integer) redisService.getMap(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY + strategyId).get(randomNum);
    }
}
