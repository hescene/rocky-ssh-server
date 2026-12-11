package cn.syo.test.strategy;

import cn.syo.domain.strategy.model.entity.RaffleAwardEntity;
import cn.syo.domain.strategy.model.entity.RaffleFactorEntity;
import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.entity.RuleMatterEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.model.vo.StrategyAwardRuleModels;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.armory.IStrategyArmoryService;
import cn.syo.domain.strategy.service.raffle.IRaffleStrategy;
import cn.syo.domain.strategy.service.rule.chain.BeforeRuleChain;
import cn.syo.domain.strategy.service.rule.impl.RuleLockFilter;
import cn.syo.domain.strategy.service.rule.tree.engine.RuleTreeExecuteEngine;
import cn.syo.domain.strategy.service.rule.tree.factory.RuleTreeFactory;
import cn.syo.domain.strategy.service.rule.tree.nodes.RuleLockNode;
import cn.syo.domain.strategy.service.rule.tree.nodes.StockDecNode;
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
    /** 兜底幸运奖 */
    private static final int LUCK_AWARD_ID = 101;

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
    private RuleLockFilter ruleLockFilter;

    @Resource
    private RuleLockNode ruleLockNode;

    @Resource
    private StockDecNode stockDecNode;

    @Resource
    private RuleTreeExecuteEngine ruleTreeExecuteEngine;

    @Resource
    private BeforeRuleChain beforeRuleChain;

    @Resource
    private IRedisService redisService;

    private Integer currentUserScore = 4500;
    private Integer originRaffleCnt;

    @Before
    public void setUp() {
        currentUserScore = 4500;
        stockDecNode.setSoldOutAwardId(null);
        originRaffleCnt = readRaffleCnt();
        clearStrategyCache();
        Assert.assertTrue("装配策略 " + STRATEGY_ID + " 应返回成功", strategyArmoryService.assembleLotteryStrategy(STRATEGY_ID));
    }

    @After
    public void tearDown() throws Exception {
        currentUserScore = 4500;
        setRaffleCnt(originRaffleCnt);
        stockDecNode.setSoldOutAwardId(null);
    }

    @Test
    public void test_chainBuildUsesIndependentNodes() {
        var chainA = beforeRuleChain.buildChain(List.of("rule_blacklist", "rule_weight"));
        var chainB = beforeRuleChain.buildChain(List.of("rule_blacklist"));

        Assert.assertNotNull("黑名单+权重规则应能构建过滤链", chainA);
        Assert.assertNotNull("仅有黑名单规则时也应能构建过滤链", chainB);
        Assert.assertNotSame("每次构建必须使用独立节点，避免并发共享 next 指针", chainA, chainB);
        Assert.assertNull("没有匹配规则时应返回 null，由调用方放行",
                beforeRuleChain.buildChain(List.of("rule_unknown")));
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

    @Test
    public void test_centerRuleLockFilterBoundary() throws Exception {
        // 奖品锁定要求：107 需 1 次、108 需 2 次、109 需 6 次；101 无锁定规则
        setRaffleCnt(0);
        assertCenterTakeOver(107);
        assertCenterTakeOver(108);
        assertCenterTakeOver(109);
        assertCenterAllow(101, 101);

        setRaffleCnt(1);
        assertCenterAllow(107, 107);
        assertCenterTakeOver(108);
        assertCenterTakeOver(109);

        setRaffleCnt(2);
        assertCenterAllow(108, 108);
        assertCenterTakeOver(109);

        setRaffleCnt(6);
        assertCenterAllow(109, 109);
    }

    @Test
    public void test_centerRuleModelsMapped() {
        StrategyAwardRuleModels models107 = strategyRepository.queryStrategyAwardRuleModels(STRATEGY_ID, 107);
        Assert.assertEquals("rule_lock,rule_luck_award", models107.getRuleModels());
        Assert.assertArrayEquals(new String[]{"rule_lock"}, models107.getCenterRulesModes());

        StrategyAwardRuleModels models101 = strategyRepository.queryStrategyAwardRuleModels(STRATEGY_ID, 101);
        Assert.assertEquals("rule_random,rule_luck_award", models101.getRuleModels());
        // rule_random 未注册规则，不能抛异常；且不属于中置规则
        Assert.assertEquals(0, models101.getCenterRulesModes().length);

        // 规则为空时安全返回空数组
        StrategyAwardRuleModels empty = StrategyAwardRuleModels.builder()
                .strategyId(STRATEGY_ID).awardId(0).ruleModels(null).build();
        Assert.assertEquals(0, empty.getCenterRulesModes().length);
    }

    @Test
    public void test_lockedAwardsFallBack() throws Exception {
        // 低于权重档位，走整体奖池；抽奖次数 0，所有锁定奖品都应进入兜底流程
        setUserScore(4999);
        setRaffleCnt(0);

        Set<Integer> unlockedAwards = Set.of(101, 102, 103, 104, 105, 106);
        int fallbackTimes = 0;
        int grantedTimes = 0;
        for (int i = 0; i < DRAW_TIMES; i++) {
            RaffleAwardEntity award = raffle(NORMAL_USER_ID);
            Assert.assertNotNull("第 " + (i + 1) + " 次抽奖结果不应为空", award);
            if (award.getAwardId() == LUCK_AWARD_ID) {
                fallbackTimes++;
            } else {
                grantedTimes++;
                Assert.assertTrue(
                        "未解锁的奖品不能发放，实际发放了 " + award.getAwardId(),
                        unlockedAwards.contains(award.getAwardId())
                );
            }
        }
        log.info("锁定状态抽奖 {} 次：正常发放 {} 次，兜底 {} 次", DRAW_TIMES, grantedTimes, fallbackTimes);
        Assert.assertTrue("抽奖次数不足时应出现兜底流程，实际 " + fallbackTimes + " 次", fallbackTimes > 0);
        Assert.assertTrue("非锁定奖品应能正常发放", grantedTimes > 0);
    }

    @Test
    public void test_unlockedAwardsGranted() throws Exception {
        // 抽奖次数足以解锁全部锁定奖品，不应再走兜底
        setUserScore(4999);
        setRaffleCnt(10);

        Map<Integer, Integer> hits = draw(NORMAL_USER_ID, DRAW_TIMES);
        log.info("全部解锁后的抽奖分布：{}", hits);

        Set<Integer> configuredAwards = configuredAwardIds();
        Assert.assertTrue("抽奖结果必须落在策略配置奖品内：" + hits.keySet(), configuredAwards.containsAll(hits.keySet()));
        Assert.assertTrue("抽奖次数足够时不应出现兜底结果", hits.values().stream().mapToInt(Integer::intValue).sum() == DRAW_TIMES);
        Assert.assertTrue("已解锁的奖品 107 应能正常抽中，实际分布：" + hits, hits.containsKey(107));
    }

    @Test
    public void test_treeLockedAwardFallsBackToLuckAward() throws Exception {
        setRaffleCnt(0);
        RaffleAwardEntity award = ruleTreeExecuteEngine.runEngine(treeMatter(107));
        Assert.assertEquals("未解锁时应走 luck award 分支", LUCK_AWARD_ID, award.getAwardId().intValue());
    }

    @Test
    public void test_treeUnlockedAwardPassesStock() throws Exception {
        setRaffleCnt(10);
        stockDecNode.setSoldOutAwardId(null);
        RaffleAwardEntity award = ruleTreeExecuteEngine.runEngine(treeMatter(107));
        Assert.assertEquals("已解锁且库存充足时应返回原奖品", 107, award.getAwardId().intValue());
    }

    @Test
    public void test_treeStockInsufficientFallsBackToLuckAward() throws Exception {
        setRaffleCnt(10);
        stockDecNode.setSoldOutAwardId(108);
        RaffleAwardEntity award = ruleTreeExecuteEngine.runEngine(treeMatter(108));
        Assert.assertEquals("库存不足时应走 luck award 分支", LUCK_AWARD_ID, award.getAwardId().intValue());
    }

    @Test
    public void test_treeUnlockedAwardWithStockReturnsAward() throws Exception {
        setRaffleCnt(10);
        stockDecNode.setSoldOutAwardId(null);
        RaffleAwardEntity award = ruleTreeExecuteEngine.runEngine(treeMatter(108));
        Assert.assertEquals("已解锁且库存充足时应返回原奖品", 108, award.getAwardId().intValue());
    }

    private RuleTreeFactory.RuleMatter treeMatter(Integer awardId) {
        return RuleTreeFactory.RuleMatter.builder()
                .userId(NORMAL_USER_ID)
                .strategyId(STRATEGY_ID)
                .awardId(awardId)
                .build();
    }

    private void assertCenterTakeOver(Integer drawnAwardId) {
        RuleActionEntity<RuleActionEntity.RaffleCenterEntity> result = filterCenterLock(drawnAwardId);
        Assert.assertEquals(
                "奖品 " + drawnAwardId + " 未满足解锁次数时应被中置规则接管",
                RuleLogicCheckTypeVO.TAKE_OVER.getCode(),
                result.getCode()
        );
        Assert.assertNull("被接管时不应返回奖品ID", result.getData().getAwardId());
        Assert.assertEquals("rule_lock", result.getRuleModel());
    }

    private void assertCenterAllow(Integer drawnAwardId, Integer expectedAwardId) {
        RuleActionEntity<RuleActionEntity.RaffleCenterEntity> result = filterCenterLock(drawnAwardId);
        Assert.assertEquals(
                "奖品 " + drawnAwardId + " 已满足解锁次数时应放行",
                RuleLogicCheckTypeVO.ALLOW.getCode(),
                result.getCode()
        );
        Assert.assertEquals(expectedAwardId, result.getData().getAwardId());
    }

    private RuleActionEntity<RuleActionEntity.RaffleCenterEntity> filterCenterLock(Integer awardId) {
        RuleMatterEntity matter = new RuleMatterEntity();
        matter.setUserId(NORMAL_USER_ID);
        matter.setStrategyId(STRATEGY_ID);
        matter.setAwardId(awardId);
        matter.setRuleModel("rule_lock");
        return ruleLockFilter.filter(matter);
    }

    /** 读取规则树 lock 节点中模拟的用户抽奖次数 */
    private Integer readRaffleCnt() {
        return ruleLockNode.getRaffleCnt();
    }

    /** 同步修改规则树节点和旧过滤器中模拟的用户抽奖次数 */
    private void setRaffleCnt(Integer raffleCnt) throws Exception {
        ruleLockNode.setRaffleCnt(raffleCnt);

        Field field = RuleLockFilter.class.getDeclaredField("raffleCnt");
        field.setAccessible(true);
        field.set(ruleLockFilter, raffleCnt);
    }

    private RaffleAwardEntity raffle(Long userId) throws Exception {
        return raffleStrategy.performRaffle(RaffleFactorEntity.builder()
                .userId(userId)
                .strategyId(STRATEGY_ID)
                .useScore(currentUserScore)
                .build());
    }

    private Map<Integer, Integer> draw(Long userId, int times) throws Exception {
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

    /** 设置本次抽奖使用的模拟用户积分 */
    private void setUserScore(int score) {
        currentUserScore = score;
    }
}
