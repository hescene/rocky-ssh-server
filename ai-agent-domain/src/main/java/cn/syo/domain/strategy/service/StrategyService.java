package cn.syo.domain.strategy.service;

import cn.syo.domain.strategy.model.StrategyAwardEntity;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.types.common.Constants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.*;

import static cn.syo.types.common.Constants.StrategyRuleModel.RULE_WEIGHT;

/**
 * @author syo
 * @description 策略装配兵工厂服务，用于初始化每个策略的概率分布表
 * @date 2026-10-14 18:36
 */
@Slf4j
@Service
public class StrategyService implements IStrategyArmoryService, IStrategyDispatchService {

    @Resource
    IStrategyRepository strategyRepository;

    @Override
    public boolean assembleLotteryStrategy(Integer strategyId) {
        // 1. 先将整体抽奖进行装配再装配具体规则
        List<StrategyAwardEntity> strategyAwardEntities = strategyRepository.queryStrategyAwardListByStrategyId(strategyId);
        if (strategyAwardEntities == null
                || strategyAwardEntities.isEmpty()
                || !assembleLotteryStrategy(strategyId, null, strategyAwardEntities)) {
            return false;
        }

        // 2. 再装配其他规则
        List<String> ruleModels = strategyRepository.queryStrategyRuleModels(strategyId);

        // 3. 再处理不同的ruleModels
        return assembleLotteryStrategyWithDiffRuleModels(strategyId, ruleModels, strategyAwardEntities);
    }

    private boolean assembleLotteryStrategyWithDiffRuleModels(Integer strategyId, List<String> ruleModels, List<StrategyAwardEntity> strategyAwardEntities) {
        if (ruleModels == null || ruleModels.isEmpty()) {
            return true;
        }

        boolean result;
        for (String ruleModel : ruleModels) {
            if (ruleModel.equalsIgnoreCase(RULE_WEIGHT.ruleModelId())) {
                result = assembleRuleWeightStrategy(strategyId, strategyAwardEntities);
            } else {
                // TODO 有其他规则后续再处理
                continue;
            }
            if (!result) {
                return false;
            }
        }
        return true;
    }

    private boolean assembleRuleWeightStrategy(Integer strategyId, List<StrategyAwardEntity> strategyAwardEntities) {
        Map<String, Set<String>> allRuleWeights = strategyRepository.queryStrategyRuleWeights(strategyId);
        if (allRuleWeights == null || allRuleWeights.isEmpty()) {
            return true;
        }

        boolean result;
        for (Map.Entry<String, Set<String>> entry : allRuleWeights.entrySet()) {
            String ruleKey = entry.getKey();
            Set<String> ruleValues = entry.getValue();
            List<StrategyAwardEntity> filtered_awards = strategyAwardEntities.stream()
                    .filter(x -> ruleValues.contains(x.getAwardId().toString()))
                    .toList();
            if (filtered_awards.isEmpty() ||
                    !assembleLotteryStrategy(strategyId, ruleKey, filtered_awards)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 为对应策略对应规则的抽奖装配
     * @param strategyId 策略ID
     * @param ruleKey 策略规则Key
     * @param strategyAwardEntityList 策略奖品实体列表（用于计算概率）
     * @return 对应策略对应规则的抽奖装配结果
     */
    private boolean assembleLotteryStrategy(Integer strategyId, String ruleKey, List<StrategyAwardEntity>  strategyAwardEntityList) {
        // 1. 统一按照0.0001作为最小的单位
        BigDecimal awardRateUnit = new BigDecimal("0.0001");

        // 2. 计算总概率
        BigDecimal rateRange = strategyAwardEntityList.stream()
                .map(StrategyAwardEntity::getAwardRate)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // 3. 计算总个数
        List<Integer> strategyAwardSearchRateTables = new ArrayList<>(
                rateRange.divide(awardRateUnit, 0, RoundingMode.CEILING).intValue());

        // 4. 填充
        for (StrategyAwardEntity strategyAwardEntity : strategyAwardEntityList) {
            int fillNum = strategyAwardEntity.getAwardRate().divide(awardRateUnit, 0, RoundingMode.CEILING).intValue();
            for (int i = 0; i < fillNum; ++i) {
                strategyAwardSearchRateTables.add(strategyAwardEntity.getAwardId());
            }
        }

        // 5. 打乱
        Collections.shuffle(strategyAwardSearchRateTables);

        // 6. 生成Map
        Map<Integer, Integer> strategyAwardSearchRateMap = new LinkedHashMap<>();
        for (int i = 0; i < strategyAwardSearchRateTables.size(); ++i) {
            strategyAwardSearchRateMap.put(i, strategyAwardSearchRateTables.get(i));
        }

        // 7. 存放在Redis
        return strategyRepository.storeStrategyAwardSearchTableToRedis(strategyId, ruleKey,
                strategyAwardSearchRateTables.size() - 1, strategyAwardSearchRateMap);
    }

    @Override
    public Integer getRandomAwardId(Integer strategyId) {
        try {
            // 1. 先获取生成随机数的最大范围
            Integer numRange = strategyRepository.getStrategyNumRange(strategyId);
            if (numRange == null) {
                log.warn("策略 {} 尚未装配抽奖概率表", strategyId);
                return null;
            }

            // 2. 获取奖品Id
            return strategyRepository.getStrategyAwardIdFromRedisAssembleTable(strategyId, null, new SecureRandom().nextInt(numRange + 1));
        } catch (IllegalArgumentException e) {
            log.error(String.valueOf(e.fillInStackTrace()));
            return null;
        }
    }

    @Override
    public Integer getRandomAwardId(Integer strategyId, String ruleKey) {
        try {
            // 1. 先获取生成随机数的最大范围
            Integer numRange = strategyRepository.getStrategyNumRange(strategyId, ruleKey);
            if (numRange == null) {
                log.warn("策略 {} 规则 {} 尚未装配抽奖概率表", strategyId, ruleKey);
                return null;
            }

            // 2. 获取奖品Id
            return strategyRepository.getStrategyAwardIdFromRedisAssembleTable(strategyId, ruleKey, new SecureRandom().nextInt(numRange + 1));
        } catch (IllegalArgumentException e) {
            log.error(String.valueOf(e.fillInStackTrace()));
            return null;
        }
    }
}
