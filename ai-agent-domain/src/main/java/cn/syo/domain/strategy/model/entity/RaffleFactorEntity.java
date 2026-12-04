package cn.syo.domain.strategy.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 抽奖因子实体
 * @date 2026-11-18 21:54
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RaffleFactorEntity {
    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 策略ID
     */
    private Integer strategyId;

    /**
     * 策略ID
     */
    private Integer awardId;

    /**
     * 用户已使用的积分，用于权重规则
     */
    private Integer useScore;
}
