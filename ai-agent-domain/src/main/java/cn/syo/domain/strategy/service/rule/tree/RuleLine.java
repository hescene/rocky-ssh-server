package cn.syo.domain.strategy.service.rule.tree;

import lombok.Getter;
import lombok.Setter;

/**
 * @author syo
 * @description 节点线
 * @date 2026-12-05 09:47
 */
public abstract class RuleLine<T, U> {
    /**
     * 线的开始节点
     */
    @Setter
    @Getter
    protected RuleNode<T, U> from;

    /**
     * 线的结束节点
     */
    @Setter
    @Getter
    protected RuleNode<T, U> to;


    public abstract boolean decide(U conditionMatter);

}
