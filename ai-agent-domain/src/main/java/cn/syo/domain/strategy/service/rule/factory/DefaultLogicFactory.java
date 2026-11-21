package cn.syo.domain.strategy.service.rule.factory;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.service.annotation.RuleFilter;
import cn.syo.domain.strategy.service.rule.ILogicFilter;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author syo
 * @description 默认规则工厂，用于扫描注册抽奖规则过滤器
 * @date 2026-11-18 22:38
 */
@Service
@Slf4j
public class DefaultLogicFactory {

    /**
     * 存放扫描到的规则过滤器（策略模式）
     */
    public Map<String, ILogicFilter<?>> logicFilterMap = new ConcurrentHashMap<>();

    /**
     * 构造函数通过参数注入所有过滤器（使用Spring提供的能力实现注解方式的策略模式）
     */
    public DefaultLogicFactory(List<ILogicFilter<?>> logicFilters) {
        log.info("✨总共扫描到抽奖过滤器个数：{}", logicFilters.size());
        logicFilters.forEach(logicFilter -> {
            RuleFilter ruleFilter = AnnotationUtils.findAnnotation(logicFilter.getClass(), RuleFilter.class);
            if (null != ruleFilter) {
                logicFilterMap.put(ruleFilter.ruleModel().getCode(), logicFilter);
            }
        });
    }

    /**
     * 获取所有注册的规则Filter
     * @param <T> 无
     * @return 所有注册的规则Filter
     */
    public <T extends RuleActionEntity.RaffleEntity> Map<String, ILogicFilter<T>> openLogicFilter() {
        return (Map<String, ILogicFilter<T>>) (Map<?, ?>) logicFilterMap;
    }

    @Getter
    @AllArgsConstructor
    public enum RuleModel {

        RULE_WIGHT("rule_weight","【抽奖前规则】根据抽奖权重返回可抽奖范围KEY", "before"),
        RULE_BLACKLIST("rule_blacklist","【抽奖前规则】黑名单规则过滤，命中黑名单则直接返回", "before"),
        RULE_LOCK("rule_lock","【抽奖中置规则】用户抽奖n次后才解锁奖品", "center"),
        RULE_LUCK_AWARD("rule_luck_award","【抽奖后置规则】如果抽中了当前不满条件的奖品则返回兜底奖品", "after"),

        ;

        private final String code;
        private final String info;
        private final String type;

        public static boolean isCenter(String code) {
            return matchType(code, "center");
        }

        public static boolean isBefore(String code) {
            return matchType(code, "before");
        }

        public static boolean isAfter(String code) {
            return matchType(code, "after");
        }

        /** 按规则 code 判断规则类型；未注册的规则（如奖品级 rule_random）返回 false */
        private static boolean matchType(String code, String type) {
            if (code == null) {
                return false;
            }
            for (RuleModel model : values()) {
                if (model.code.equalsIgnoreCase(code.trim())) {
                    return model.type.equalsIgnoreCase(type);
                }
            }
            return false;
        }


    }
}
