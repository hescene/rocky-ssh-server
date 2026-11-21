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
import java.util.Comparator;
import java.util.List;

@Slf4j
@Component
@RuleFilter(ruleModel = DefaultLogicFactory.RuleModel.RULE_WIGHT)
public class RuleWeightFilter implements ILogicFilter<RuleActionEntity.RaffleBeforeEntity> {

    @Resource
    private IStrategyRepository repository;

    // 模拟用户积分
    public Integer userScore = 4500;

    @Override
    public RuleActionEntity<RuleActionEntity.RaffleBeforeEntity> filter(RuleMatterEntity ruleMatterEntity) {
        Long userId = ruleMatterEntity.getUserId();
        Integer strategyId = ruleMatterEntity.getStrategyId();
        String ruleModel = ruleMatterEntity.getRuleModel(); // 这里需要填rule_blacklist

        log.info("🔔 权重规则过滤 userId:{}, strategyId:{}, ruleModel:{}",
                userId, strategyId, ruleModel);

        String ruleValue = repository.queryStrategyAwardRuleValue(strategyId, null, ruleModel);
        if (StringUtils.isBlank(ruleValue)) {
            log.warn("策略 {} 未配置权重规则", strategyId);
            return allow();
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
            return allow();
        }

        // 2. 寻找用户积分区间，如果比最少的还少则不存在权重区间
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

        return allow();

    }

    private RuleActionEntity<RuleActionEntity.RaffleBeforeEntity> allow() {
        return RuleActionEntity.<RuleActionEntity.RaffleBeforeEntity>builder()
                .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                .build();
    }
}
