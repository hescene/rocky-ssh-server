package cn.syo.test.strategy;

import cn.syo.domain.strategy.model.entity.RaffleAwardEntity;
import cn.syo.domain.strategy.model.entity.RaffleFactorEntity;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.armory.IStrategyArmoryService;
import cn.syo.domain.strategy.service.raffle.IRaffleStrategy;
import cn.syo.domain.strategy.service.rule.impl.RuleWeightFilter;
import cn.syo.infrastructure.persistent.redis.IRedisService;
import cn.syo.types.common.Constants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.syo.domain.common.CommonTools.redisKeyJoin;

/**
 * @author syo
 * @description 抽奖前置过滤规则测试：黑名单、权重规则与互斥关系
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class DefaultRaffleStrategyTest {

    private static final Integer STRATEGY_ID = 100001;

    /** 黑名单规则：100:100001,100001,100003，命中后固定发放奖品 100 */
    private static final Long BLACKLIST_USER_ID = 100001L;
    /** 非黑名单用户，会继续走权重过滤 */
    private static final Long NORMAL_USER_ID = 100002L;
    private static final Integer BLACKLIST_AWARD_ID = 100;

    /** 权重规则 5000：102,103,104,105,107 */
    private static final String WEIGHT_KEY_5000 = "5000";
    private static final Set<Integer> WEIGHT_5000_AWARDS = Set.of(102, 103, 104, 105, 107);
    /** 权重规则 6000：102,103,104,105,106,107,108,109 */
    private static final String WEIGHT_KEY_6000 = "6000";
    private static final Set<Integer> WEIGHT_6000_AWARDS = Set.of(102, 103, 104, 105, 106, 107, 108, 109);

    /** 单次用例的抽奖次数，兼顾概率覆盖与执行耗时 */
    private static final int DRAW_TIMES = 2000;

    @Resource
    private IRaffleStrategy raffleStrategy;

    @Resource
    private IStrategyArmoryService strategyArmoryService;

    @Resource
    private IStrategyRepository strategyRepository;

    @Resource
    private RuleWeightFilter ruleWeightFilter;

    @Resource
    private IRedisService redisService;

    private Integer originUserScore;

    @Before
    public void setUp() {
        originUserScore = ruleWeightFilter.userScore;
        clearStrategyCache();
        Assert.assertTrue("装配策略 " + STRATEGY_ID + " 应返回成功", strategyArmoryService.assembleLotteryStrategy(STRATEGY_ID));
    }

    @After
    public void tearDown() {
        ruleWeightFilter.userScore = originUserScore;
    }

    @Test
    public void test_blacklistUserOnlyGetsFixedAward() throws Exception {
        // 即使积分达到最高权重档位，黑名单依然优先且与权重规则互斥
        setUserScore(6500);

        for (int i = 0; i < 100; i++) {
            RaffleAwardEntity award = raffle(BLACKLIST_USER_ID);
            Assert.assertNotNull("黑名单用户第 " + (i + 1) + " 次抽奖结果不应为空", award);
            Assert.assertEquals("黑名单用户只能抽中固定奖品 " + BLACKLIST_AWARD_ID, BLACKLIST_AWARD_ID, award.getAwardId());
        }
    }

    @Test
    public void test_normalUserBelowWeightThresholdUsesDefaultPool() throws Exception {
        // 4999 < 最低权重档位 5000，不走权重规则，使用整体奖池
        setUserScore(4999);

        Set<Integer> configuredAwards = configuredAwardIds();
        Map<Integer, Integer> hits = draw(NORMAL_USER_ID, DRAW_TIMES);

        Assert.assertEquals("抽奖总次数应等于统计总数", DRAW_TIMES, hits.values().stream().mapToInt(Integer::intValue).sum());
        Assert.assertTrue("抽奖结果必须落在策略配置奖品内：" + hits.keySet(), configuredAwards.containsAll(hits.keySet()));
        Assert.assertTrue("未达权重档位时应能抽中整体奖池中的奖品 101，实际：" + hits, hits.containsKey(101));
        Assert.assertTrue("未达权重档位时应覆盖多个奖品，实际：" + hits.keySet(), hits.size() >= 5);
    }

    @Test
    public void test_weightRule5000() throws Exception {
        // 5000 <= 积分 < 6000，命中权重规则 5000 的奖池
        setUserScore(5000);

        Map<Integer, Integer> hits = draw(NORMAL_USER_ID, DRAW_TIMES);
        log.info("权重规则[{}]抽奖分布：{}", WEIGHT_KEY_5000, hits);

        Assert.assertEquals("抽奖总次数应等于统计总数", DRAW_TIMES, hits.values().stream().mapToInt(Integer::intValue).sum());
        Assert.assertTrue(
                "权重规则[5000]抽中的奖品必须在 " + WEIGHT_5000_AWARDS + " 内，实际：" + hits.keySet(),
                WEIGHT_5000_AWARDS.containsAll(hits.keySet())
        );
        assertNoAwards(hits, Set.of(101, 106, 108, 109), WEIGHT_KEY_5000);
        Assert.assertTrue("权重规则[5000]应覆盖高概率奖品 102~105，实际：" + hits.keySet(), hits.keySet().containsAll(Set.of(102, 103, 104, 105)));
    }

    @Test
    public void test_weightRule6000() throws Exception {
        // 积分 >= 6000，命中最高权重档位，奖池不包含 101 且范围比 5000 更广
        setUserScore(6000);

        Map<Integer, Integer> hits = draw(NORMAL_USER_ID, DRAW_TIMES);
        log.info("权重规则[{}]抽奖分布：{}", WEIGHT_KEY_6000, hits);

        Assert.assertEquals("抽奖总次数应等于统计总数", DRAW_TIMES, hits.values().stream().mapToInt(Integer::intValue).sum());
        Assert.assertTrue(
                "权重规则[6000]抽中的奖品必须在 " + WEIGHT_6000_AWARDS + " 内，实际：" + hits.keySet(),
                WEIGHT_6000_AWARDS.containsAll(hits.keySet())
        );
        assertNoAwards(hits, Set.of(101), WEIGHT_KEY_6000);
        Assert.assertTrue(
                "权重规则[6000]应覆盖 5000 档位之外的奖品 106/107，实际：" + hits.keySet(),
                hits.keySet().containsAll(Set.of(106, 107))
        );
    }

    @Test
    public void test_weightRuleConfigMatchedAssembledPools() {
        Map<String, Set<String>> ruleWeights = strategyRepository.queryStrategyRuleWeights(STRATEGY_ID);
        Assert.assertNotNull("策略 " + STRATEGY_ID + " 应存在权重规则", ruleWeights);

        Assert.assertTrue("应存在权重档位 " + WEIGHT_KEY_5000, ruleWeights.containsKey(WEIGHT_KEY_5000));
        Assert.assertTrue("应存在权重档位 " + WEIGHT_KEY_6000, ruleWeights.containsKey(WEIGHT_KEY_6000));
        Assert.assertEquals(
                "权重档位 5000 的奖品范围不正确",
                WEIGHT_5000_AWARDS,
                toAwardIds(ruleWeights.get(WEIGHT_KEY_5000))
        );
        Assert.assertEquals(
                "权重档位 6000 的奖品范围不正确",
                WEIGHT_6000_AWARDS,
                toAwardIds(ruleWeights.get(WEIGHT_KEY_6000))
        );
    }

    private RaffleAwardEntity raffle(Long userId) {
        return raffleStrategy.performRaffle(RaffleFactorEntity.builder()
                .userId(userId)
                .strategyId(STRATEGY_ID)
                .build());
    }

    private Map<Integer, Integer> draw(Long userId, int times) {
        Map<Integer, Integer> hits = new HashMap<>();
        for (int i = 0; i < times; i++) {
            RaffleAwardEntity award = raffle(userId);
            Assert.assertNotNull("第 " + (i + 1) + " 次抽奖结果不应为空", award);
            Assert.assertNotNull("第 " + (i + 1) + " 次抽奖结果奖品ID不应为空", award.getAwardId());
            hits.merge(award.getAwardId(), 1, Integer::sum);
        }
        return hits;
    }

    private void assertNoAwards(Map<Integer, Integer> hits, Set<Integer> excludedAwards, String weightKey) {
        for (Integer excludedAward : excludedAwards) {
            Assert.assertFalse(
                    "权重规则[" + weightKey + "]不应抽中范围外的奖品 " + excludedAward + "，实际命中 " + hits.get(excludedAward) + " 次",
                    hits.containsKey(excludedAward)
            );
        }
    }

    private Set<Integer> configuredAwardIds() {
        List<cn.syo.domain.strategy.model.entity.StrategyAwardEntity> awards =
                strategyRepository.queryStrategyAwardListByStrategyId(STRATEGY_ID);
        Set<Integer> awardIds = new HashSet<>();
        for (cn.syo.domain.strategy.model.entity.StrategyAwardEntity award : awards) {
            awardIds.add(award.getAwardId());
        }
        return awardIds;
    }

    private Set<Integer> toAwardIds(Set<String> awardIds) {
        Set<Integer> result = new HashSet<>();
        for (String awardId : awardIds) {
            result.add(Integer.parseInt(awardId));
        }
        return result;
    }

    /** 清理该策略的 Redis 装配数据，保证测试结果只由本次装配产生 */
    private void clearStrategyCache() {
        String strategyKey = STRATEGY_ID.toString();
        redisService.remove(redisKeyJoin(Constants.RedisKey.STRATEGY_AWARD_KEY, strategyKey));
        redisService.remove(redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY, strategyKey));
        redisService.remove(redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY, strategyKey));

        Map<String, Set<String>> ruleWeights = strategyRepository.queryStrategyRuleWeights(STRATEGY_ID);
        if (ruleWeights != null) {
            for (String ruleKey : ruleWeights.keySet()) {
                redisService.remove(redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_RANGE_KEY, strategyKey, ruleKey));
                redisService.remove(redisKeyJoin(Constants.RedisKey.STRATEGY_RATE_TABLE_KEY, strategyKey, ruleKey));
            }
        }
    }

    /** 通过反射修改 RuleWeightFilter 中的模拟用户积分 */
    private void setUserScore(int score) throws Exception {
        Field field = RuleWeightFilter.class.getDeclaredField("userScore");
        field.setAccessible(true);
        field.set(ruleWeightFilter, score);
    }
}
