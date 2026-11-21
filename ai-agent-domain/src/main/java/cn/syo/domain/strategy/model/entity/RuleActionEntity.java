package cn.syo.domain.strategy.model.entity;

import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import lombok.*;

/**
 * @author syo
 * @description
 * @date 2026-11-18 21:46
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RuleActionEntity<T extends RuleActionEntity.RaffleEntity> {

    /**
     * 过滤器执行结果code
     */
    private String code = RuleLogicCheckTypeVO.ALLOW.getCode();
    /**
     * 过滤器执行结果info
     */
    private String info = RuleLogicCheckTypeVO.ALLOW.getInfo();
    /**
     * 过滤执行结果规则
     */
    private String ruleModel;
    /**
     * 过滤器执行结果数据
     */
    private T data;

    static public class RaffleEntity {

    }

    @EqualsAndHashCode(callSuper = false)
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    static public class RaffleBeforeEntity extends RaffleEntity {
        /**
         * 策略ID
         */
        private Integer strategyId;
        /**
         * 策略规则权重Key，用于执行下一步抽奖中的动作
         */
        private String ruleWeightKey;
        /**
         * 奖品ID，如果被黑名单规则拦截则这里显示过滤结果
         */
        private Integer awardId;
    }

    @EqualsAndHashCode(callSuper = true)
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    static public class RaffleCenterEntity extends RaffleEntity {
        /**
         * 策略ID
         */
        private Integer strategyId;

        /**
         * 奖品ID，如果被黑名单规则拦截则这里显示过滤结果
         */
        private Integer awardId;
    }

    static public class RaffleAfterEntity extends RaffleEntity {
    }

}
