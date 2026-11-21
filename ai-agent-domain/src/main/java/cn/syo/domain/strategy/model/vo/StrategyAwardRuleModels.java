package cn.syo.domain.strategy.model.vo;

import cn.syo.domain.strategy.service.rule.factory.DefaultLogicFactory;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Arrays;

/**
 * @author syo
 * @description 策略奖品包含的规则
 * @date 2026-11-21 10:56
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StrategyAwardRuleModels {
    /**
     * 策略ID
     */
    private Integer strategyId;

    /**
     * 奖品ID
     */
    private Integer awardId;

    /**
     * 策略奖品规则
     */
    private String ruleModels;

    public String[] getCenterRulesModes() {
        if (ruleModels == null || ruleModels.isBlank()) {
            return new String[0];
        }
        return Arrays.stream(ruleModels.split(","))
                .map(String::trim)
                .filter(model -> !model.isEmpty())
                .filter(DefaultLogicFactory.RuleModel::isCenter)
                .toArray(String[]::new);
    }
}
