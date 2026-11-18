package cn.syo.infrastructure.persistent.po;

import lombok.Data;

import java.util.Date;

/**
 * @author syo
 * @description 抽奖策略表实体类
 * @date 2026-10-13 13:51
 */
@Data
public class Strategy {
    /** 自增ID */
    private Integer id;
    /** 抽奖策略ID */
    private Integer strategyId;
    /** 抽奖策略描述 */
    private String strategyDesc;
    /** 抽奖策略规则 */
    private String ruleModels;
    /** 创建时间 */
    private Date createTime;
    /** 更新时间 */
    private Date updateTime;
}
