package cn.syo.domain.strategy.service.rule.tree.nodes;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.rule.tree.RuleNode;
import cn.syo.domain.strategy.service.rule.tree.factory.RuleTreeFactory;
import jakarta.annotation.Resource;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * @author syo
 * @description 规则锁节点，进行具体的业务
 * @date 2026-12-05 10:01
 */
@Component
@Slf4j
public class RuleLockNode extends RuleNode<RuleTreeFactory.RuleMatter, RuleActionEntity<RuleActionEntity.RaffleCenterEntity>> {

    @Resource
    private IStrategyRepository strategyRepository;

    /** 模拟用户已抽奖次数，真实场景应从用户抽奖记录查询 */
    @Getter
    @Setter
    private Integer raffleCnt = 10;

    @Override
    public RuleActionEntity<RuleActionEntity.RaffleCenterEntity> execute(RuleTreeFactory.RuleMatter matter) {
        Long userId = matter.getUserId();
        Integer strategyId = matter.getStrategyId();
        Integer awardId = matter.getAwardId();
        String ruleModel = "rule_lock";

        log.info("🔔 抽奖次数锁定规则过滤 userId:{}, strategyId:{}, ruleModel:rule_lock",
                userId, strategyId);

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

        int currentRaffleCnt = raffleCnt == null ? 0 : raffleCnt;
        if (lockValue > currentRaffleCnt) {
            return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                    .code(RuleLogicCheckTypeVO.TAKE_OVER.getCode())
                    .info(RuleLogicCheckTypeVO.TAKE_OVER.getInfo())
                    .ruleModel(ruleModel)
                    .data(RuleActionEntity.RaffleCenterEntity.builder().strategyId(strategyId).awardId(null).build()).build();
        }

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
