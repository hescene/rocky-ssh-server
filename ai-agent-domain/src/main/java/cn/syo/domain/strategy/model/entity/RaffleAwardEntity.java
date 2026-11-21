package cn.syo.domain.strategy.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 抽奖结果奖品实体
 * @date 2026-11-18 21:59
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RaffleAwardEntity {
    /**
     * 策略ID
     */
    private Integer strategyId;
    /**
     * 奖品ID
     */
    private Integer awardId;
    /**
     * 发奖策略
     */
    private String awardKey;
    /**
     * 奖品配置信息
     */
    private String awardConfig;
    /**
     * 奖品描述
     */
    private String awardDesc;
}
