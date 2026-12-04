package cn.syo.domain.strategy.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 规则物料实体对象，过滤规则需要的参数
 * @date 2026-11-18 21:41
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RuleMatterEntity {

    /**
     * 用户ID
     */
    private Long userId;
    /**
     * 策略ID
     */
    private Integer strategyId;
    /**
     * 抽奖奖品ID
     */
    private Integer awardId;
    /**
     * 抽奖规则类型【rule_random - 随机值计算、rule_lock - 抽奖几次后解锁、rule_luck_award - 幸运奖(兜底奖品)】
     */
    private String ruleModel;
    /**
     * 用户已经使用的积分
     */
    private Integer useScore;
}
