package cn.syo.domain.strategy.service.rule.chain;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@SuppressWarnings("all")
public class BeforeRuleChainNodeFactory {
    @Resource
    private ObjectProvider<BeforeRuleChain.BlackListFilterNode> blackListFilterNodeProvider;

    @Resource
    private ObjectProvider<BeforeRuleChain.WeightFilterNode> weightFilterNodeProvider;

    public FilterChain.FilterChainNode create(String type) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case "rule_blacklist" -> blackListFilterNodeProvider.getObject();
            case "rule_weight" -> weightFilterNodeProvider.getObject();
            default -> throw new IllegalArgumentException("未知的类型: " + type);
        };
    }
}