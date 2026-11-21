package cn.syo.infrastructure.persistent.repository;

import cn.syo.domain.strategy.model.entity.StrategyAwardEntity;
import cn.syo.domain.strategy.model.entity.StrategyEntity;
import cn.syo.domain.strategy.model.vo.StrategyAwardRuleModels;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.infrastructure.persistent.dao.IStrategyAwardDao;
import cn.syo.infrastructure.persistent.dao.IStrategyAwardRuleDao;
import cn.syo.infrastructure.persistent.dao.IStrategyDao;
import cn.syo.infrastructure.persistent.po.Strategy;
import cn.syo.infrastructure.persistent.po.StrategyAward;
import cn.syo.infrastructure.persistent.po.StrategyAwardRule;
import cn.syo.infrastructure.persistent.redis.IRedisService;
import cn.syo.types.common.Constants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import java.util.*;
import java.util.stream.Collectors;
import static cn.syo.domain.common.CommonTools.redisKeyJoin;

/**
 * @author syo
 * @description 抽奖策略领域仓储服务实现
 * @date 2026-10-14 18:51
 */
@Slf4j
@Repository
public class StrategyRepository implements IStrategyRepository {

    @Resource
    IStrategyAwardDao strategyAwardDao;

    @Resource
    IStrategyDao strategyDao;

    @Resource
    IStrategyAwardRuleDao strategyAwardRuleDao;

    @Resource
    IRedisService redisService;

    @Override
    public List<StrategyAwardEntity> queryStrategyAwardListByStrategyId(Integer strategyId) {
        // 1. 优先从缓存中读取；缓存格式变更（如实体类调整）时清理后回源数据库
        String cacheKey = redisKeyJoin(Constants.RedisKey.STRATEGY_AWARD_KEY, strategyId.toString());
        List<StrategyAwardEntity> strategyAwardEntityList = null;
        try {
            strategyAwardEntityList = redisService.getValue(cacheKey);
        } catch (Exception e) {
            log.warn("策略 {} 奖品配置缓存读取失败，清理缓存后回源数据库", strategyId, e);
            redisService.remove(cacheKey);
        }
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
    public StrategyAwardRuleModels queryStrategyAwardRuleModels(Integer strategyId, Integer awardId) {
        String ruleModels = strategyAwardDao.queryStrategyAwardRuleModels(strategyId, awardId);
        return StrategyAwardRuleModels.builder().strategyId(strategyId).awardId(awardId).ruleModels(ruleModels).build();
    }

    @Override
    public boolean storeStrategyAwardSearchTableToRedis(Integer strategyId, String ruleKey, Integer numRange, Map<Integer, Integer> table) {
        // 1. 存储抽奖策略范围值，如10000，用于生成1000以内的随机数
        String rateRangeKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY, strategyId.toString(), ruleKey);
        redisService.setValue(rateRangeKey, numRange);

        // 2. 存储概率查找表
        String rateTableKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY, strategyId.toString(), ruleKey);
        Map<Integer, Integer> cacheRateTable = redisService.getMap(rateTableKey);
        cacheRateTable.putAll(table);

        return true;
    }

    @Override
    public Integer getStrategyNumRange(Integer strategyId, String ruleKey) {
        String rateRangeKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY, strategyId.toString(), ruleKey);
        return redisService.getValue(rateRangeKey);
    }

    @Override
    public Integer getStrategyNumRange(Integer strategyId) {
        String rateRangeKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY, strategyId.toString());
        return redisService.getValue(rateRangeKey);
    }

    @Override
    public Integer getStrategyAwardIdFromRedisAssembleTable(Integer strategyId, String ruleKey, int randomNum) {
        String rateTableKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY, strategyId.toString(), ruleKey);
        return (Integer) redisService.getMap(rateTableKey).get(randomNum);
    }

    @Override
    public Map<String, Set<String>> queryStrategyRuleWeights(Integer strategyId) {
        StrategyAwardRule strategyAwardWeightRule = strategyAwardRuleDao.queryStrategyAwardWeightRuleById(strategyId);
        if (strategyAwardWeightRule == null) {
            return null;
        }

        // 权重规则配置在 rule_value 中，形如：4000:102,103,104 6000:102,103,104,105
        String weightRuleValue = strategyAwardWeightRule.getRuleValue();
        if (weightRuleValue == null || weightRuleValue.isBlank()) {
            return null;
        }

        List<String> allWeightRules = Arrays.stream(weightRuleValue.trim().split("[;\\s]+")).toList();
        HashMap<String, Set<String>> result = new HashMap<>();
        for (String allWeightRule : allWeightRules) {
            String[] parts = allWeightRule.split(Constants.COLON);
            if (parts.length < 2) {
                continue;
            }
            Set<String> awardIds = Arrays.stream(parts[1].split(Constants.SPLIT)).collect(Collectors.toSet());
            result.put(parts[0], awardIds);
        }
        return result;
    }

    @Override
    public List<String> queryStrategyRuleModels(Integer strategyId) {
        Strategy strategy = strategyDao.queryStrategyById(strategyId);
        if (null == strategy) {
            return new ArrayList<>();
        }

        return Arrays.stream(strategy.getRuleModels().split(Constants.SPLIT)).toList();
    }

    @Override
    public String queryStrategyAwardRuleValue(Integer strategyId, Integer awardId, String ruleModel) {
        return strategyAwardRuleDao.queryStrategyAwardRuleValue(strategyId, awardId, ruleModel);
    }

    @Override
    public StrategyEntity queryStrategyEntityByStrategyId(Integer strategyId) {
        Strategy strategy = strategyDao.queryStrategyById(strategyId);
        return StrategyEntity.builder()
                .strategyId(strategy.getStrategyId())
                .strategyDesc(strategy.getStrategyDesc())
                .ruleModels(strategy.getRuleModels())
                .build();
    }
}
