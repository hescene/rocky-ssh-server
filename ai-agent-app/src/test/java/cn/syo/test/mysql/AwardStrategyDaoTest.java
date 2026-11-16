package cn.syo.test.mysql;

import cn.syo.infrastructure.persistent.dao.IAwardDao;
import cn.syo.infrastructure.persistent.dao.IStrategyAwardDao;
import cn.syo.infrastructure.persistent.dao.IStrategyAwardRuleDao;
import cn.syo.infrastructure.persistent.dao.IStrategyDao;
import cn.syo.infrastructure.persistent.po.Award;
import cn.syo.infrastructure.persistent.po.Strategy;
import cn.syo.infrastructure.persistent.po.StrategyAward;
import cn.syo.infrastructure.persistent.po.StrategyAwardRule;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * @author syo
 * @description 奖品与抽奖策略相关表（award / strategy / strategy_award / strategy_award_rule）的数据库访问测试
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class AwardStrategyDaoTest {

    @Resource
    private IAwardDao awardDao;

    @Resource
    private IStrategyDao strategyDao;

    @Resource
    private IStrategyAwardDao strategyAwardDao;

    @Resource
    private IStrategyAwardRuleDao strategyAwardRuleDao;

    @Test
    public void test_visitAwardTable() {
        List<Award> awards = awardDao.queryAwardList();
        log.info("奖品表 award 记录数：{}", awards.size());
        awards.forEach(award -> log.info("奖品记录：{}", award));

        Assert.assertFalse("奖品表不应为空", awards.isEmpty());
        for (Award award : awards) {
            Assert.assertNotNull("主键 id 不能为空", award.getId());
            Assert.assertNotNull("奖品编号 awardId 不能为空", award.getAwardId());
            Assert.assertTrue(
                    "奖品对接标识 awardKey 不能为空",
                    award.getAwardKey() != null && !award.getAwardKey().trim().isEmpty()
            );
            Assert.assertNotNull("奖品内容描述 awardDesc 不能为空", award.getAwardDesc());
        }
    }

    @Test
    public void test_visitStrategyTable() {
        List<Strategy> strategies = strategyDao.queryStrategyList();
        log.info("抽奖策略表 strategy 记录数：{}", strategies.size());
        strategies.forEach(strategy -> log.info("抽奖策略记录：{}", strategy));

        Assert.assertFalse("抽奖策略表不应为空", strategies.isEmpty());
        for (Strategy strategy : strategies) {
            Assert.assertNotNull("主键 id 不能为空", strategy.getId());
            Assert.assertNotNull("抽奖策略ID strategyId 不能为空", strategy.getStrategyId());
            Assert.assertTrue(
                    "抽奖策略描述 strategyDesc 不能为空",
                    strategy.getStrategyDesc() != null && !strategy.getStrategyDesc().trim().isEmpty()
            );
        }
    }

    @Test
    public void test_visitStrategyAwardTable() {
        List<StrategyAward> strategyAwards = strategyAwardDao.queryStrategyAwardList();
        log.info("策略奖品明细 strategy_award 记录数：{}", strategyAwards.size());
        strategyAwards.forEach(item -> log.info("策略奖品记录：{}", item));

        Assert.assertFalse("策略奖品明细表不应为空", strategyAwards.isEmpty());
        for (StrategyAward item : strategyAwards) {
            Assert.assertNotNull("抽奖策略ID strategyId 不能为空", item.getStrategyId());
            Assert.assertNotNull("抽奖奖品ID awardId 不能为空", item.getAwardId());
            Assert.assertTrue(
                    "奖品标题 awardTitle 不能为空",
                    item.getAwardTitle() != null && !item.getAwardTitle().trim().isEmpty()
            );
            Assert.assertNotNull("奖品库存总量 awardCount 不能为空", item.getAwardCount());
            Assert.assertNotNull("奖品库存剩余 awardCountSurplus 不能为空", item.getAwardCountSurplus());
            Assert.assertTrue(
                    "奖品库存剩余不能大于库存总量",
                    item.getAwardCountSurplus() <= item.getAwardCount()
            );
            Assert.assertNotNull("奖品中奖概率 awardRate 不能为空", item.getAwardRate());
            Assert.assertTrue(
                    "奖品中奖概率应在 (0, 1] 区间内：" + item.getAwardRate(),
                    item.getAwardRate().compareTo(BigDecimal.ZERO) > 0
                            && item.getAwardRate().compareTo(BigDecimal.ONE) <= 0
            );
        }

        Integer strategyId = strategyAwards.get(0).getStrategyId();
        List<StrategyAward> byStrategyId = strategyAwardDao.queryStrategyAwardListByStrategyId(strategyId);
        log.info("按策略ID {} 查询到的奖品明细：{}", strategyId, byStrategyId);

        Assert.assertFalse("按策略ID查询结果不应为空", byStrategyId.isEmpty());
        for (StrategyAward item : byStrategyId) {
            Assert.assertEquals("按策略ID查询应只返回该策略的奖品", strategyId, item.getStrategyId());
        }
    }

    @Test
    public void test_visitStrategyAwardRuleTable() {
        List<StrategyAwardRule> rules = strategyAwardRuleDao.queryStrategyAwardRuleList();
        log.info("策略奖品规则 strategy_award_rule 记录数：{}", rules.size());
        rules.forEach(rule -> log.info("策略奖品规则记录：{}", rule));

        Assert.assertFalse("策略奖品规则表不应为空", rules.isEmpty());
        for (StrategyAwardRule rule : rules) {
            Assert.assertNotNull("抽奖策略ID strategyId 不能为空", rule.getStrategyId());
            Assert.assertNotNull("规则类型 ruleType 不能为空", rule.getRuleType());
            Assert.assertTrue(
                    "规则类型 ruleType 只能是 1（策略规则）或 2（奖品规则）",
                    rule.getRuleType() == 1 || rule.getRuleType() == 2
            );
            Assert.assertTrue(
                    "抽奖规则类型 ruleModel 不能为空",
                    rule.getRuleModel() != null && !rule.getRuleModel().trim().isEmpty()
            );
            if (rule.getRuleType() == 1) {
                Assert.assertNull("策略规则不需要奖品ID", rule.getAwardId());
            } else {
                Assert.assertNotNull("奖品规则必须关联奖品ID", rule.getAwardId());
            }
        }

        // 奖品规则引用的奖品必须在该策略的奖品明细中存在
        Set<String> strategyAwardKeys = new HashSet<>();
        for (StrategyAward item : strategyAwardDao.queryStrategyAwardList()) {
            strategyAwardKeys.add(item.getStrategyId() + ":" + item.getAwardId());
        }
        for (StrategyAwardRule rule : rules) {
            if (rule.getRuleType() != 2) {
                continue;
            }
            String key = rule.getStrategyId() + ":" + rule.getAwardId();
            Assert.assertTrue(
                    "奖品规则引用了未配置的奖品：" + key,
                    strategyAwardKeys.contains(key)
            );
        }
    }
}
