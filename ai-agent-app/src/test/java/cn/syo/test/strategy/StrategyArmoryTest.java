package cn.syo.test.strategy;

import cn.syo.domain.strategy.model.StrategyAwardEntity;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.IStrategyArmory;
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

/**
 * @author syo
 * @description 策略装配与随机抽奖测试
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class StrategyArmoryTest {

    private static final Integer STRATEGY_ID = 100001;

    /** 策略装配时使用的最小概率单位，与 StrategyArmory 保持一致 */
    private static final BigDecimal AWARD_RATE_UNIT = new BigDecimal("0.0001");

    @Resource
    private IStrategyArmory strategyArmory;

    @Resource
    private IStrategyRepository strategyRepository;

    @Resource
    private IRedisService redisService;

    private String rangeKey;
    private String tableKey;
    private String awardKey;

    @Before
    public void setUp() {
        rangeKey = Constants.RedisKey.STRATEGY_RATE_RANGE_KEY + STRATEGY_ID;
        tableKey = Constants.RedisKey.STRATEGY_RATE_TABLE_KEY + STRATEGY_ID;
        awardKey = Constants.RedisKey.STRATEGY_AWARD_KEY + STRATEGY_ID;
        // 清理上一次装配的数据，保证 Redis 中的结果完全由本次装配产生
        redisService.remove(rangeKey);
        redisService.remove(tableKey);
        redisService.remove(awardKey);
    }

    @Test
    public void test_assembleLotteryStrategy() {
        // 1. 读取数据库中的策略奖品配置，作为期望值
        List<StrategyAwardEntity> awards = strategyRepository.queryStrategyAwardListByStrategyId(STRATEGY_ID);
        Assert.assertFalse("策略 " + STRATEGY_ID + " 的奖品配置不应为空", awards.isEmpty());

        Map<Integer, Integer> expectedCounts = new HashMap<>();
        int expectedTableSize = 0;
        for (StrategyAwardEntity award : awards) {
            int fillNum = award.getAwardRate()
                    .divide(AWARD_RATE_UNIT, 0, RoundingMode.CEILING)
                    .intValue();
            expectedCounts.merge(award.getAwardId(), fillNum, Integer::sum);
            expectedTableSize += fillNum;
        }
        int expectedNumRange = expectedTableSize - 1;
        log.info("策略 {} 期望装配总数：{}，随机数范围：[0, {}]", STRATEGY_ID, expectedTableSize, expectedNumRange);

        // 2. 执行装配
        boolean success = strategyArmory.assembleLotteryStrategy(STRATEGY_ID);
        Assert.assertTrue("装配策略 " + STRATEGY_ID + " 应返回成功", success);

        // 3. 校验 Redis 中的随机数范围
        Integer numRange = redisService.getValue(rangeKey);
        Assert.assertNotNull("Redis 中应存在随机数范围键：" + rangeKey, numRange);
        Assert.assertEquals("随机数范围应为装配总数减一", expectedNumRange, numRange.intValue());
        log.info("Redis 随机数范围校验通过：{}", numRange);

        // 4. 校验 Redis 中的概率查找表
        RMap<Integer, Integer> rateTable = redisService.getMap(tableKey);
        Assert.assertEquals("概率查找表大小应与装配总数一致", expectedTableSize, rateTable.size());

        Set<Integer> keys = rateTable.readAllKeySet();
        Assert.assertEquals("概率查找表下标数量应与装配总数一致", expectedTableSize, keys.size());
        Assert.assertTrue("概率查找表应包含下标 0", keys.contains(0));
        Assert.assertTrue("概率查找表应包含最大下标 " + expectedNumRange, keys.contains(expectedNumRange));

        // 5. 校验每个奖品的中奖次数与配置概率一致
        Map<Integer, Integer> actualCounts = new HashMap<>();
        for (Integer awardId : rateTable.readAllValues()) {
            actualCounts.merge(awardId, 1, Integer::sum);
        }
        Assert.assertEquals(
                "概率查找表中的奖品种类应与配置一致",
                expectedCounts.keySet(),
                actualCounts.keySet()
        );
        for (Map.Entry<Integer, Integer> entry : expectedCounts.entrySet()) {
            Assert.assertEquals(
                    "奖品 " + entry.getKey() + " 的分布数量不正确",
                    entry.getValue().intValue(),
                    actualCounts.getOrDefault(entry.getKey(), 0).intValue()
            );
        }
        log.info("Redis 概率查找表校验通过，奖品分布：{}", actualCounts);

        // 6. 策略奖品配置应已写入缓存
        Assert.assertTrue("策略奖品配置应缓存到 Redis：" + awardKey, redisService.isExists(awardKey));
        List<StrategyAwardEntity> cachedAwards = redisService.getValue(awardKey);
        Assert.assertNotNull("缓存的策略奖品配置不应为空", cachedAwards);
        Assert.assertEquals("缓存的策略奖品数量应与数据库一致", awards.size(), cachedAwards.size());
    }

    @Test
    public void test_getRandomAwardId() {
        // 先完成装配，确保 Redis 中存在概率查找表
        Assert.assertTrue("装配策略 " + STRATEGY_ID + " 应返回成功", strategyArmory.assembleLotteryStrategy(STRATEGY_ID));

        List<StrategyAwardEntity> awards = strategyRepository.queryStrategyAwardListByStrategyId(STRATEGY_ID);
        Set<Integer> configuredAwardIds = new HashSet<>();
        for (StrategyAwardEntity award : awards) {
            configuredAwardIds.add(award.getAwardId());
        }

        // 1. 多次抽奖，校验结果都落在配置的奖品范围内
        int drawTimes = 20000;
        Map<Integer, Integer> hits = new HashMap<>();
        for (int i = 0; i < drawTimes; i++) {
            Integer awardId = strategyArmory.getRandomAwardId(STRATEGY_ID);
            Assert.assertNotNull("第 " + (i + 1) + " 次抽奖结果不应为空", awardId);
            Assert.assertTrue("抽中的奖品 " + awardId + " 必须在策略配置范围内", configuredAwardIds.contains(awardId));
            hits.merge(awardId, 1, Integer::sum);
        }
        log.info("策略 {} 抽奖 {} 次，奖品分布：{}", STRATEGY_ID, drawTimes, hits);

        int totalHits = hits.values().stream().mapToInt(Integer::intValue).sum();
        Assert.assertEquals("抽奖总次数应与统计总数一致", drawTimes, totalHits);
        Assert.assertTrue("多次抽奖应覆盖多个奖品，实际只抽到：" + hits.keySet(), hits.size() >= 5);

        // 2. 概率校验：概率不低于 0.5% 的奖品，命中比例应接近配置概率（允许 30% 相对误差）
        for (StrategyAwardEntity award : awards) {
            BigDecimal rate = award.getAwardRate();
            if (rate.compareTo(new BigDecimal("0.005")) < 0) {
                continue;
            }
            int expected = rate.multiply(BigDecimal.valueOf(drawTimes)).intValue();
            int actual = hits.getOrDefault(award.getAwardId(), 0);
            double deviation = Math.abs(actual - expected) / (double) expected;
            log.info("奖品 {} 期望命中约 {} 次，实际 {} 次，偏差 {}%",
                    award.getAwardId(), expected, actual, String.format("%.2f", deviation * 100));
            Assert.assertTrue(
                    "奖品 " + award.getAwardId() + " 的命中比例偏差过大：期望约 " + expected + " 次，实际 " + actual + " 次",
                    deviation <= 0.3
            );
        }
    }
}
