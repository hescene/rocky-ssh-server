package cn.syo.test.strategy;

import cn.syo.domain.strategy.model.entity.StrategyAwardEntity;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.armory.IStrategyArmoryService;
import cn.syo.domain.strategy.service.armory.IStrategyDispatchService;
import cn.syo.infrastructure.persistent.redis.IRedisService;
import cn.syo.types.common.Constants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.redisson.api.RMap;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import static cn.syo.domain.common.CommonTools.redisKeyJoin;

/**
 * @author syo
 * @description 策略装配、规则权重装配与随机抽奖测试
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class StrategyArmoryDispatchServiceTest {

    private static final Integer STRATEGY_ID = 100001;

    /** 策略装配时使用的最小概率单位，与 StrategyService 保持一致 */
    private static final BigDecimal AWARD_RATE_UNIT = new BigDecimal("0.0001");

    private static final int DRAW_TIMES = 20000;

    @Resource
    private IStrategyArmoryService strategyArmoryService;

    @Resource
    private IStrategyDispatchService strategyDispatchService;

    @Resource
    private IStrategyRepository strategyRepository;

    @Resource
    private IRedisService redisService;

    private String baseRangeKey;
    private String baseTableKey;
    private String awardCacheKey;
    private Map<String, Set<String>> ruleWeights;

    @Before
    public void setUp() {
        baseRangeKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY, STRATEGY_ID.toString());
        baseTableKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY, STRATEGY_ID.toString());
        awardCacheKey = redisKeyJoin(Constants.RedisKey.STRATEGY_AWARD_KEY, STRATEGY_ID.toString());

        // 清理上一次装配的数据，保证 Redis 中的结果完全由本次装配产生
        redisService.remove(baseRangeKey);
        redisService.remove(baseTableKey);
        redisService.remove(awardCacheKey);

        ruleWeights = strategyRepository.queryStrategyRuleWeights(STRATEGY_ID);
        if (ruleWeights != null) {
            for (String ruleKey : ruleWeights.keySet()) {
                redisService.remove(redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY, STRATEGY_ID.toString(), ruleKey));
                redisService.remove(redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY, STRATEGY_ID.toString(), ruleKey));
            }
        }
    }

    @Test
    public void test_assembleLotteryStrategy() {
        List<StrategyAwardEntity> awards = queryAwards();
        Map<Integer, Integer> expectedBaseCounts = expectedCounts(awards);

        // 1. 执行装配
        boolean success = strategyArmoryService.assembleLotteryStrategy(STRATEGY_ID);
        Assert.assertTrue("装配策略 " + STRATEGY_ID + " 应返回成功", success);

        // 2. 校验基础概率查找表
        assertRedisAssembleTable("基础概率表", baseRangeKey, baseTableKey, expectedBaseCounts);

        // 3. 策略奖品配置应已写入缓存
        Assert.assertTrue("策略奖品配置应缓存到 Redis：" + awardCacheKey, redisService.isExists(awardCacheKey));
        List<StrategyAwardEntity> cachedAwards = redisService.getValue(awardCacheKey);
        Assert.assertNotNull("缓存的策略奖品配置不应为空", cachedAwards);
        Assert.assertEquals("缓存的策略奖品数量应与数据库一致", awards.size(), cachedAwards.size());

        // 4. 校验规则权重装配：rule_weight -> 6000 -> 102,103,...
        Assert.assertNotNull("策略 " + STRATEGY_ID + " 应存在规则权重配置", ruleWeights);
        Assert.assertFalse("规则权重配置不应为空", ruleWeights.isEmpty());
        for (Map.Entry<String, Set<String>> entry : ruleWeights.entrySet()) {
            String ruleKey = entry.getKey();
            Set<String> ruleAwardIds = entry.getValue();

            List<StrategyAwardEntity> weightAwards = awards.stream()
                    .filter(award -> ruleAwardIds.contains(award.getAwardId().toString()))
                    .toList();
            Assert.assertFalse("权重规则 " + ruleKey + " 对应的奖品不应为空", weightAwards.isEmpty());

            String weightRangeKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY, STRATEGY_ID.toString(), ruleKey);
            String weightTableKey = redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY, STRATEGY_ID.toString(), ruleKey);
            assertRedisAssembleTable("权重规则[" + ruleKey + "]概率表", weightRangeKey, weightTableKey, expectedCounts(weightAwards));

            Set<Integer> excludedAwardIds = awards.stream()
                    .map(StrategyAwardEntity::getAwardId)
                    .filter(awardId -> !ruleAwardIds.contains(awardId.toString()))
                    .collect(Collectors.toSet());
            if (!excludedAwardIds.isEmpty()) {
                RMap<Integer, Integer> weightRateTable = redisService.getMap(weightTableKey);
                Set<Integer> actualAwardIds = new HashSet<>(weightRateTable.readAllValues());
                for (Integer excludedAwardId : excludedAwardIds) {
                    Assert.assertFalse(
                            "权重规则[" + ruleKey + "]的概率表不应包含范围外的奖品 " + excludedAwardId,
                            actualAwardIds.contains(excludedAwardId)
                    );
                }
            }
            log.info("权重规则[{}]装配校验通过，包含奖品：{}", ruleKey, weightAwards.stream().map(StrategyAwardEntity::getAwardId).toList());
        }
    }

    @Test
    public void test_getRandomAwardId() {
        Assert.assertTrue("装配策略 " + STRATEGY_ID + " 应返回成功", strategyArmoryService.assembleLotteryStrategy(STRATEGY_ID));

        List<StrategyAwardEntity> awards = queryAwards();
        Set<Integer> configuredAwardIds = awards.stream()
                .map(StrategyAwardEntity::getAwardId)
                .collect(Collectors.toSet());

        // 1. 多次抽奖，校验结果都落在配置的奖品范围内
        Map<Integer, Integer> hits = new HashMap<>();
        for (int i = 0; i < DRAW_TIMES; i++) {
            Integer awardId = strategyDispatchService.getRandomAwardId(STRATEGY_ID);
            Assert.assertNotNull("第 " + (i + 1) + " 次抽奖结果不应为空", awardId);
            Assert.assertTrue("抽中的奖品 " + awardId + " 必须在策略配置范围内", configuredAwardIds.contains(awardId));
            hits.merge(awardId, 1, Integer::sum);
        }
        log.info("策略 {} 抽奖 {} 次，奖品分布：{}", STRATEGY_ID, DRAW_TIMES, hits);

        Assert.assertTrue("多次抽奖应覆盖多个奖品，实际只抽到：" + hits.keySet(), hits.size() >= 5);
        assertDistribution("基础抽奖", awards, hits);
    }

    @Test
    public void test_getRandomAwardIdWithRuleWeight() {
        Assert.assertTrue("装配策略 " + STRATEGY_ID + " 应返回成功", strategyArmoryService.assembleLotteryStrategy(STRATEGY_ID));
        Assert.assertNotNull("策略 " + STRATEGY_ID + " 应存在规则权重配置", ruleWeights);
        Assert.assertFalse("规则权重配置不应为空", ruleWeights.isEmpty());

        List<StrategyAwardEntity> awards = queryAwards();
        for (Map.Entry<String, Set<String>> entry : ruleWeights.entrySet()) {
            String ruleKey = entry.getKey();
            Set<String> ruleAwardIds = entry.getValue();
            List<StrategyAwardEntity> weightAwards = awards.stream()
                    .filter(award -> ruleAwardIds.contains(award.getAwardId().toString()))
                    .toList();
            Set<Integer> allowedAwardIds = weightAwards.stream()
                    .map(StrategyAwardEntity::getAwardId)
                    .collect(Collectors.toSet());
            Set<Integer> excludedAwardIds = awards.stream()
                    .map(StrategyAwardEntity::getAwardId)
                    .filter(awardId -> !allowedAwardIds.contains(awardId))
                    .collect(Collectors.toSet());

            // 1. 按权重规则抽奖，结果必须落在规则指定的奖品范围内
            Map<Integer, Integer> hits = new HashMap<>();
            for (int i = 0; i < DRAW_TIMES; i++) {
                Integer awardId = strategyDispatchService.getRandomAwardId(STRATEGY_ID, ruleKey);
                Assert.assertNotNull("权重规则[" + ruleKey + "]第 " + (i + 1) + " 次抽奖结果不应为空", awardId);
                Assert.assertTrue(
                        "权重规则[" + ruleKey + "]抽中的奖品 " + awardId + " 不在规则范围内",
                        allowedAwardIds.contains(awardId)
                );
                hits.merge(awardId, 1, Integer::sum);
            }
            log.info("权重规则[{}]抽奖 {} 次，奖品分布：{}", ruleKey, DRAW_TIMES, hits);

            // 2. 规则范围外的奖品一次都不应出现
            for (Integer excludedAwardId : excludedAwardIds) {
                Assert.assertFalse(
                        "权重规则[" + ruleKey + "]不应抽到范围外的奖品 " + excludedAwardId + "，实际命中 " + hits.get(excludedAwardId) + " 次",
                        hits.containsKey(excludedAwardId)
                );
            }

            // 3. 规则内奖品的命中比例应与配置概率一致
            Assert.assertTrue("权重规则[" + ruleKey + "]抽奖应覆盖多个奖品：" + hits.keySet(), hits.size() >= 5);
            assertDistribution("权重规则[" + ruleKey + "]抽奖", weightAwards, hits);
        }
    }

    private List<StrategyAwardEntity> queryAwards() {
        List<StrategyAwardEntity> awards = strategyRepository.queryStrategyAwardListByStrategyId(STRATEGY_ID);
        Assert.assertFalse("策略 " + STRATEGY_ID + " 的奖品配置不应为空", awards.isEmpty());
        return awards;
    }

    /** 按装配规则计算每个奖品的期望分布数量 */
    private Map<Integer, Integer> expectedCounts(List<StrategyAwardEntity> awards) {
        Map<Integer, Integer> counts = new HashMap<>();
        for (StrategyAwardEntity award : awards) {
            int fillNum = award.getAwardRate()
                    .divide(AWARD_RATE_UNIT, 0, RoundingMode.CEILING)
                    .intValue();
            counts.merge(award.getAwardId(), fillNum, Integer::sum);
        }
        return counts;
    }

    /** 校验 Redis 中的随机数范围与概率查找表 */
    private void assertRedisAssembleTable(String name, String rangeKey, String tableKey, Map<Integer, Integer> expectedCounts) {
        int expectedTableSize = expectedCounts.values().stream().mapToInt(Integer::intValue).sum();
        int expectedNumRange = expectedTableSize - 1;

        Integer numRange = redisService.getValue(rangeKey);
        Assert.assertNotNull(name + "：Redis 中应存在随机数范围键 " + rangeKey, numRange);
        Assert.assertEquals(name + "：随机数范围应为装配总数减一", expectedNumRange, numRange.intValue());

        RMap<Integer, Integer> rateTable = redisService.getMap(tableKey);
        Assert.assertEquals(name + "：概率查找表大小应与装配总数一致", expectedTableSize, rateTable.size());

        Set<Integer> keys = rateTable.readAllKeySet();
        Assert.assertEquals(name + "：概率查找表下标数量应与装配总数一致", expectedTableSize, keys.size());
        Assert.assertTrue(name + "：概率查找表应包含下标 0", keys.contains(0));
        Assert.assertTrue(name + "：概率查找表应包含最大下标 " + expectedNumRange, keys.contains(expectedNumRange));

        Map<Integer, Integer> actualCounts = new HashMap<>();
        for (Integer awardId : rateTable.readAllValues()) {
            actualCounts.merge(awardId, 1, Integer::sum);
        }
        Assert.assertEquals(name + "：概率查找表中的奖品种类应与配置一致", expectedCounts.keySet(), actualCounts.keySet());
        for (Map.Entry<Integer, Integer> entry : expectedCounts.entrySet()) {
            Assert.assertEquals(
                    name + "：奖品 " + entry.getKey() + " 的分布数量不正确",
                    entry.getValue().intValue(),
                    actualCounts.getOrDefault(entry.getKey(), 0).intValue()
            );
        }
        log.info("{}校验通过：总数 {}，随机数范围 [0, {}]，奖品分布：{}", name, expectedTableSize, expectedNumRange, actualCounts);
    }

    /** 抽奖分布校验：概率不低于 0.5% 的奖品，命中比例应接近其在当前奖池中的占比（允许 30% 相对误差） */
    private void assertDistribution(String name, List<StrategyAwardEntity> awards, Map<Integer, Integer> hits) {
        int totalHits = hits.values().stream().mapToInt(Integer::intValue).sum();
        Assert.assertEquals(name + "：抽奖总次数应与统计总数一致", DRAW_TIMES, totalHits);

        BigDecimal totalRate = awards.stream()
                .map(StrategyAwardEntity::getAwardRate)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        for (StrategyAwardEntity award : awards) {
            BigDecimal rate = award.getAwardRate();
            if (rate.compareTo(new BigDecimal("0.005")) < 0) {
                continue;
            }
            int expected = rate.divide(totalRate, 6, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(DRAW_TIMES))
                    .intValue();
            int actual = hits.getOrDefault(award.getAwardId(), 0);
            double deviation = Math.abs(actual - expected) / (double) expected;
            log.info("{}：奖品 {} 期望命中约 {} 次，实际 {} 次，偏差 {}%",
                    name, award.getAwardId(), expected, actual, String.format("%.2f", deviation * 100));
            Assert.assertTrue(
                    name + "：奖品 " + award.getAwardId() + " 的命中比例偏差过大，期望约 " + expected + " 次，实际 " + actual + " 次",
                    deviation <= 0.3
            );
        }
    }
}
