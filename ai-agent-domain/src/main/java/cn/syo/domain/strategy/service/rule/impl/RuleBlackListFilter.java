package cn.syo.domain.strategy.service.rule.impl;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.entity.RuleMatterEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.annotation.RuleFilter;
import cn.syo.domain.strategy.service.rule.ILogicFilter;
import cn.syo.domain.strategy.service.rule.factory.DefaultLogicFactory;
import cn.syo.types.common.Constants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import java.util.Arrays;
import java.util.List;

/**
 * @author syo
 * @description 抽奖前置规则，黑名单用户过滤规则
 * @date 2026-11-18 23:18
 */
@Slf4j
@Component
@RuleFilter(ruleModel = DefaultLogicFactory.RuleModel.RULE_BLACKLIST)
public class RuleBlackListFilter implements ILogicFilter<RuleActionEntity.RaffleBeforeEntity> {

    @Resource
    private IStrategyRepository repository;

    @Override
    public RuleActionEntity<RuleActionEntity.RaffleBeforeEntity> filter(RuleMatterEntity ruleMatterEntity) {
        Long userId = ruleMatterEntity.getUserId();
        Integer strategyId = ruleMatterEntity.getStrategyId();
        String ruleModel = ruleMatterEntity.getRuleModel(); // 这里需要填rule_blacklist

        log.info("🔔 黑名单规则过滤 userId:{}, strategyId:{}, ruleModel:{}",
                userId, strategyId, ruleModel);

        // 1. 查询该策略的黑名单规则(策略黑名单规则不需要awardId)
        String rule = repository.queryStrategyAwardRuleValue(strategyId, null, ruleModel);
        if (StringUtils.isBlank(rule)) {
            log.warn("策略 {} 未配置黑名单规则，直接放行", strategyId);
            return allow();
        }
        String[] splitBlackListRule = rule.trim().split(Constants.COLON);
        if (splitBlackListRule.length < 2) {
            log.warn("策略 {} 黑名单规则配置格式不正确：{}", strategyId, rule);
            return allow();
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
        return allow();
    }

    private RuleActionEntity<RuleActionEntity.RaffleBeforeEntity> allow() {
        return RuleActionEntity.<RuleActionEntity.RaffleBeforeEntity>builder()
                .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                .build();
    }
}
