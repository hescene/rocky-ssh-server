package cn.syo.domain.strategy.service;

import cn.syo.domain.strategy.model.StrategyAwardEntity;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.*;

/**
 * @author syo
 * @description 策略装配兵工厂服务，用于初始化每个策略的概率分布表
 * @date 2026-10-14 18:36
 */
@Slf4j
@Service
public class StrategyArmory implements IStrategyArmory {

    @Resource
    IStrategyRepository strategyRepository;

    @Override
    public boolean assembleLotteryStrategy(Integer strategyId) {
        // 1. 获取策略奖品实体列表
        List<StrategyAwardEntity> strategyAwardEntityList = strategyRepository.queryStrategyAwardListByStrategyId(strategyId);

        // 2. 统一按照0.0001作为最小的单位
        BigDecimal awardRateUnit = new BigDecimal("0.0001");

        // 3. 计算总概率
        BigDecimal rateRange = strategyAwardEntityList.stream()
                .map(StrategyAwardEntity::getAwardRate)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // 4. 计算总个数
        List<Integer> strategyAwardSearchRateTables = new ArrayList<>(
                rateRange.divide(awardRateUnit, 0, RoundingMode.CEILING).intValue());

        // 5. 填充
        for (StrategyAwardEntity strategyAwardEntity : strategyAwardEntityList) {
            int fillNum = strategyAwardEntity.getAwardRate().divide(awardRateUnit, 0, RoundingMode.CEILING).intValue();
            for (int i = 0; i < fillNum; ++i) {
                strategyAwardSearchRateTables.add(strategyAwardEntity.getAwardId());
            }
        }

        // 6. 打乱
        Collections.shuffle(strategyAwardSearchRateTables);

        // 7. 生成Map
        Map<Integer, Integer> strategyAwardSearchRateMap = new LinkedHashMap<>();
        for (int i = 0; i < strategyAwardSearchRateTables.size(); ++i) {
            strategyAwardSearchRateMap.put(i, strategyAwardSearchRateTables.get(i));
        }

        // 8. 存放在Redis
        return strategyRepository.storeStrategyAwardSearchTableToRedis(strategyId,
                strategyAwardSearchRateTables.size() - 1, strategyAwardSearchRateMap);
    }

    @Override
    public Integer getRandomAwardId(Integer strategyId) {
        try {
            // 1. 先获取生成随机数的最大范围
            Integer numRange = strategyRepository.getStrategyNumRange(strategyId);

            // 2. 获取奖品Id
            return strategyRepository.getStrategyAwardIdFromRedisAssembleTable(strategyId, new SecureRandom().nextInt(numRange + 1));
        } catch (IllegalArgumentException e) {
            log.error(String.valueOf(e.fillInStackTrace()));
            return null;
        }
    }
}
