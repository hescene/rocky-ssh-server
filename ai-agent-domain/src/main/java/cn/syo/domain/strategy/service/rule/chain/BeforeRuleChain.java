package cn.syo.domain.strategy.service.rule.chain;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.entity.RuleMatterEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.rule.factory.DefaultLogicFactory;
import cn.syo.types.common.Constants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

@Slf4j
@SuppressWarnings("all")
@Component
public class BeforeRuleChain extends FilterChain<RuleMatterEntity, RuleActionEntity, List<String>> {

    private static final List<String> ruleCodePriortyList = List.of("rule_blacklist", "rule_weight");

    @Resource
    private BeforeRuleChainNodeFactory beforeRuleChainNodeFactory;


    private static RuleActionEntity<RuleActionEntity.RaffleBeforeEntity> allow() {
        return RuleActionEntity.<RuleActionEntity.RaffleBeforeEntity>builder()
                .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                .build();
    }

    @Component
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    @Slf4j
    public static class BlackListFilterNode extends FilterChainNode<RuleMatterEntity, RuleActionEntity> {

        @Resource
        private IStrategyRepository repository;

        @Override
        public RuleActionEntity filter(RuleMatterEntity ruleMatterEntity) {
            Long userId = ruleMatterEntity.getUserId();
            Integer strategyId = ruleMatterEntity.getStrategyId();

            log.info("🔔 黑名单规则过滤 userId:{}, strategyId:{}, ruleModel:rule_blacklist",
                    userId, strategyId);

            // 1. 查询该策略的黑名单规则(策略黑名单规则不需要awardId)
            String rule = repository.queryStrategyAwardRuleValue(strategyId, null, "rule_blacklist");
            if (StringUtils.isBlank(rule)) {
                log.warn("策略 {} 未配置黑名单规则，直接放行", strategyId);
                return next.filter(ruleMatterEntity);
            }
            String[] splitBlackListRule = rule.trim().split(Constants.COLON);
            if (splitBlackListRule.length < 2) {
                log.warn("策略 {} 黑名单规则配置格式不正确：{}", strategyId, rule);
                return next.filter(ruleMatterEntity);
            }
            Integer ruleAwardId = Integer.parseInt(splitBlackListRule[0]);
            List<String> ruleUserIdList = Arrays.stream(splitBlackListRule[1].split(Constants.SPLIT)).toList();

            // 2. 查询当前用户是在黑名单则返回接管状态
            if (ruleUserIdList.contains(userId.toString())) {
                return RuleActionEntity.<RuleActionEntity.RaffleBeforeEntity>builder()
                        .ruleModel(DefaultLogicFactory.RuleModel.RULE_BLACKLIST.getCode())
                        .data(RuleActionEntity.RaffleBeforeEntity.builder()
                                .strategyId(ruleMatterEntity.getStrategyId())
                                .awardId(ruleAwardId)
                                .build())
                        .code(RuleLogicCheckTypeVO.TAKE_OVER.getCode())
                        .info(RuleLogicCheckTypeVO.TAKE_OVER.getInfo())
                        .build();
            }

            // 3. 如果当前用户不在黑名单则进入下一个过滤器
            return next.filter(ruleMatterEntity);
        }
    }

    @Component
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    @Slf4j
    public static class WeightFilterNode extends FilterChainNode<RuleMatterEntity, RuleActionEntity> {

        @Resource
        private IStrategyRepository repository;

        @Override
        public RuleActionEntity filter(RuleMatterEntity ruleMatterEntity) {
            Long userId = ruleMatterEntity.getUserId();
            Integer strategyId = ruleMatterEntity.getStrategyId();

            log.info("🔔 权重规则过滤 userId:{}, strategyId:{}, ruleModel:rule_weight",
                    userId, strategyId);

            String ruleValue = repository.queryStrategyAwardRuleValue(strategyId, null, "rule_weight");
            if (StringUtils.isBlank(ruleValue)) {
                log.warn("策略 {} 未配置权重规则", strategyId);
                return next.filter(ruleMatterEntity);
            }

            // 1. 获取所有权重Key（多组权重用分号或空格分隔）
            List<String> weightRuleGroups = Arrays.stream(ruleValue.trim().split("[;\\s]+"))
                    .filter(StringUtils::isNotBlank)
                    .toList();
            List<String> ruleKeys = weightRuleGroups.stream()
                    .map(x -> x.split(Constants.COLON))
                    .filter(parts -> parts.length >= 2)
                    .map(parts -> parts[0])
                    .sorted(Comparator.comparingInt(Integer::parseInt))
                    .toList();
            if (ruleKeys.isEmpty()) {
                log.warn("策略 {} 权重规则配置格式不正确：{}", strategyId, ruleValue);
                return next.filter(ruleMatterEntity);
            }

            // 2. 寻找用户积分区间，如果比最少的还少则不存在权重区间
            int userScore = ruleMatterEntity.getUseScore() == null ? 0 : ruleMatterEntity.getUseScore();
            String targetKey = null;
            for (int i = 0; i < ruleKeys.size() - 1; i++) {
                int curKey = Integer.parseInt(ruleKeys.get(i));
                int nextKey = Integer.parseInt(ruleKeys.get(i + 1));
                if (userScore >= curKey && userScore < nextKey) {
                    targetKey = ruleKeys.get(i);
                }
            }

            if (userScore >= Integer.parseInt(ruleKeys.get(ruleKeys.size() - 1))) {
                targetKey = ruleKeys.get(ruleKeys.size() - 1);
            }

            // 3. 如果需要过滤权重则需要被接管进行处理
            if (null != targetKey) {
                return RuleActionEntity.<RuleActionEntity.RaffleBeforeEntity>builder()
                        .data(RuleActionEntity.RaffleBeforeEntity.builder()
                                .strategyId(strategyId)
                                .ruleWeightKey(targetKey)
                                .build())
                        .ruleModel(DefaultLogicFactory.RuleModel.RULE_WIGHT.getCode())
                        .code(RuleLogicCheckTypeVO.TAKE_OVER.getCode())
                        .info(RuleLogicCheckTypeVO.TAKE_OVER.getInfo())
                        .build();
            }

            return next.filter(ruleMatterEntity);
        }
    }

    @Component
    @Slf4j
    public static class DefaultNode extends FilterChainNode<RuleMatterEntity, RuleActionEntity> {

        @Resource
        private IStrategyRepository repository;

        @Override
        public RuleActionEntity filter(RuleMatterEntity ruleMatterEntity) {
            return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                    .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                    .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                    .build();
        }
    }

    @Override
    public FilterChainNode<RuleMatterEntity, RuleActionEntity> buildChain(List<String> logics) {

        if (logics == null || logics.isEmpty()) {
            return null;
        }

        FilterChainNode cur = null;
        FilterChainNode start = null;
        for (var rule : ruleCodePriortyList) {
            if (logics.stream().anyMatch(x -> rule.equalsIgnoreCase(x))) {
                if (cur == null) {
                    cur = beforeRuleChainNodeFactory.create(rule);
                    start = cur;
                } else {
                    FilterChainNode next = beforeRuleChainNodeFactory.create(rule);
                    cur.setNext(next);
                    cur = next;
                }
            }
        }

        if (cur != null) {
            cur.setNext(new DefaultNode());
        }
        return start;
    }

}
