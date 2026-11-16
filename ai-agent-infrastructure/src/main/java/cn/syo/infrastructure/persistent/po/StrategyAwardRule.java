package cn.syo.infrastructure.persistent.po;

import lombok.Data;

import java.util.Date;

/**
 * @author syo
 * @description 策略奖品规则表实体类
 * @date 2026-10-13 14:07
 */
@Data
public class StrategyAwardRule {
    /** 自增ID */
    private Integer id;
    /** 抽奖策略ID */
    private Integer strategyId;
    /** 抽奖奖品ID【规则类型为策略，则不需要奖品ID】 */
    private Integer awardId;
    /** 抽象规则类型；1-策略规则、2-奖品规则 */
    private Integer ruleType;
    /** 抽奖规则类型【rule_random - 随机值计算、rule_lock - 抽奖几次后解锁、rule_luck_award - 幸运奖(兜底奖品)】 */
    private String ruleModel;
    /** 抽奖规则比值 */
    private String ruleValue;
    /** 抽奖规则描述 */
    private String ruleDesc;
    /** 创建时间 */
    private Date createTime;
    /** 更新时间 */
    private Date updateTime;
}
