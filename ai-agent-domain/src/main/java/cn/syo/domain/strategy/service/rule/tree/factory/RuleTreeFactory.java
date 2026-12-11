package cn.syo.domain.strategy.service.rule.tree.factory;

import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.service.rule.tree.RuleNode;
import cn.syo.domain.strategy.service.rule.tree.lines.RuleLockToLuckAwardLine;
import cn.syo.domain.strategy.service.rule.tree.lines.RuleLockToStockDecLine;
import cn.syo.domain.strategy.service.rule.tree.lines.StockDecToLuckAwardLine;
import cn.syo.domain.strategy.service.rule.tree.nodes.LuckAwardNode;
import cn.syo.domain.strategy.service.rule.tree.nodes.RuleLockNode;
import cn.syo.domain.strategy.service.rule.tree.nodes.StockDecNode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class RuleTreeFactory {

    @Resource
    private RuleLockNode ruleLockNode;

    @Resource
    private StockDecNode stockDecNode;

    @Resource
    private LuckAwardNode luckAwardNode;

    @Resource
    private RuleLockToLuckAwardLine ruleLockToLuckAwardLine;

    @Resource
    private RuleLockToStockDecLine ruleLockToStockDecLine;

    @Resource
    private StockDecToLuckAwardLine stockDecToLuckAwardLine;

    private RuleNode<RuleMatter, RuleActionEntity<RuleActionEntity.RaffleCenterEntity>> root;

    @Data
    @Builder
    public static class RuleMatter {
        /**
         * 用户ID
         */
        private Long userId;

        /**
         * 策略ID
         */
        private Integer strategyId;

        /**
         * 奖品ID
         */
        private Integer awardId;
    }

    /**
     * 规则树只在启动时装配一次；节点和线都是单例，重复装配会不断累积分支
     */
    @PostConstruct
    public void init() {
        ruleLockNode.addLine(ruleLockToLuckAwardLine);
        ruleLockNode.addLine(ruleLockToStockDecLine);
        stockDecNode.addLine(stockDecToLuckAwardLine);

        ruleLockToLuckAwardLine.setFrom(ruleLockNode);
        ruleLockToLuckAwardLine.setTo(luckAwardNode);

        ruleLockToStockDecLine.setFrom(ruleLockNode);
        ruleLockToStockDecLine.setTo(stockDecNode);

        stockDecToLuckAwardLine.setFrom(stockDecNode);
        stockDecToLuckAwardLine.setTo(luckAwardNode);

        this.root = ruleLockNode;
    }

    public RuleNode<RuleMatter, RuleActionEntity<RuleActionEntity.RaffleCenterEntity>> buildRuleTree() {
        return root;
    }

}
