package cn.syo.domain.strategy.service.rule.chain;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.entity.RuleMatterEntity;
import java.util.List;

/**
 * @author syo
 * @description 过滤链
 * @date 2026-12-04 21:34
 */
@SuppressWarnings("all")
public abstract class FilterChain<T, U, B> {

    public abstract FilterChainNode<RuleMatterEntity, RuleActionEntity> buildChain(List<String> logics);

    public abstract static class FilterChainNode<T, U> {
        /**
         * 下一个过滤节点
         */
        protected FilterChainNode<T, U> next;

        /**
         * 设置下一个节点
         * @param next 下一个节点
         */
        public void setNext(FilterChainNode<T, U> next) {
            this.next = next;
        }

        abstract public U filter(T matter);
    }

    public abstract FilterChainNode<T, U> buildChain(B b);
}
