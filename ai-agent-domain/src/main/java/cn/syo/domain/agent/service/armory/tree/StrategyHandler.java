package cn.syo.domain.agent.service.armory.tree;

/**
 * 装配策略树处理节点接口（替代原 xfg-wrench 依赖，消除其打入的 Spring Boot 3 spring.factories 冲突）
 */
public interface StrategyHandler<T, D, R> {

    @SuppressWarnings("rawtypes")
    StrategyHandler DEFAULT = (requestParameter, dynamicContext) -> null;

    R apply(T requestParameter, D dynamicContext) throws Exception;
}
