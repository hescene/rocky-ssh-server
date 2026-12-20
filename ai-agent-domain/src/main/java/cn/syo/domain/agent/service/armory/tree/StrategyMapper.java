package cn.syo.domain.agent.service.armory.tree;

/**
 * 装配策略树路由映射接口
 */
public interface StrategyMapper<T, D, R> {

    StrategyHandler<T, D, R> get(T requestParameter, D dynamicContext) throws Exception;
}
