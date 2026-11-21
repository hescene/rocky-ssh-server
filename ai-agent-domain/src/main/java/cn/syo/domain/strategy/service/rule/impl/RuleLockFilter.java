package cn.syo.domain.strategy.service.rule.impl;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.entity.RuleMatterEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.annotation.RuleFilter;
import cn.syo.domain.strategy.service.rule.ILogicFilter;
import cn.syo.domain.strategy.service.rule.factory.DefaultLogicFactory;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * @author syo
 * @description 抽奖
 * @date 2026-11-21 10:15
 */
@Slf4j
@Component
@RuleFilter(ruleModel = DefaultLogicFactory.RuleModel.RULE_LOCK)
public class RuleLockFilter implements ILogicFilter<RuleActionEntity.RaffleCenterEntity> {

    @Resource
    private IStrategyRepository strategyRepository;

    // 模拟用户抽奖次数
    private Integer raffleCnt = 10;

    @Override
    public RuleActionEntity<RuleActionEntity.RaffleCenterEntity> filter(RuleMatterEntity ruleMatterEntity) {
        Long userId = ruleMatterEntity.getUserId();
        Integer strategyId = ruleMatterEntity.getStrategyId();
        Integer awardId = ruleMatterEntity.getAwardId();
        String ruleModel = ruleMatterEntity.getRuleModel();

        log.info("🔔 抽奖次数锁定规则过滤 userId:{}, strategyId:{}, ruleModel:{}",
                userId, strategyId, ruleModel);

        String ruleValue = strategyRepository.queryStrategyAwardRuleValue(strategyId, awardId, ruleModel);
        if (StringUtils.isBlank(ruleValue)) {
            // 未配置锁定规则视为可直接领取
            return allow(strategyId, awardId, ruleModel);
        }

        int lockValue;
        try {
            lockValue = Integer.parseInt(ruleValue.trim());
        } catch (NumberFormatException e) {
            log.warn("策略 {} 奖品 {} 的锁定规则配置不合法：{}，按可领取处理", strategyId, awardId, ruleValue);
            return allow(strategyId, awardId, ruleModel);
        }

        // 1. 抽奖次数未达到解锁要求，交给后续兜底逻辑处理
        if (lockValue > raffleCnt) {
            return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                    .code(RuleLogicCheckTypeVO.TAKE_OVER.getCode())
                    .info(RuleLogicCheckTypeVO.TAKE_OVER.getInfo())
                    .ruleModel(ruleModel)
                    .data(RuleActionEntity.RaffleCenterEntity.builder().strategyId(strategyId).awardId(null).build()).build();
        }

        // 2. 已满足抽奖次数，返回抽中的奖品
        return allow(strategyId, awardId, ruleModel);
    }

    private RuleActionEntity<RuleActionEntity.RaffleCenterEntity> allow(Integer strategyId, Integer awardId, String ruleModel) {
        return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                .ruleModel(ruleModel)
                .data(RuleActionEntity.RaffleCenterEntity.builder().strategyId(strategyId).awardId(awardId).build()).build();
    }
}
