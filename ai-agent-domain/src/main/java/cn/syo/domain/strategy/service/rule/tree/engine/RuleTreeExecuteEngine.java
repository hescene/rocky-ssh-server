package cn.syo.domain.strategy.service.rule.tree.engine;

import cn.syo.domain.strategy.model.entity.RaffleAwardEntity;
import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.service.rule.tree.RuleLine;
import cn.syo.domain.strategy.service.rule.tree.RuleNode;
import cn.syo.domain.strategy.service.rule.tree.factory.RuleTreeFactory;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.List;

/**
 * @author syo
 * @description 规则树执行引擎
 * @date 2026-12-05 10:33
 */
@Service
@Slf4j
public class RuleTreeExecuteEngine {
    @Resource
    private RuleTreeFactory ruleTreeFactory;

    public RaffleAwardEntity runEngine(RuleTreeFactory.RuleMatter ruleMatter) throws Exception {

        // 1. 从规则树头开始执行
        RuleNode<RuleTreeFactory.RuleMatter, RuleActionEntity<RuleActionEntity.RaffleCenterEntity>> currentNode =
                ruleTreeFactory.buildRuleTree();

        RuleActionEntity<RuleActionEntity.RaffleCenterEntity> result = null;
        while (currentNode != null){
            // 2.1 先执行树节点的逻辑
            RuleActionEntity<RuleActionEntity.RaffleCenterEntity> nodeResult =
                    currentNode.execute(ruleMatter);
            if (nodeResult == null) {
                throw new IllegalStateException("规则节点执行结果为空: " + currentNode.getClass().getSimpleName());
            }

            // 2.2 然后遍历线找到第一个满足条件的
            List<RuleLine<RuleTreeFactory.RuleMatter, RuleActionEntity<RuleActionEntity.RaffleCenterEntity>>> lines 
                    = currentNode.getLines();

            // 2.3 如果当前没线则当前节点就是最终结果
            if (lines == null || lines.isEmpty()) {
                result = nodeResult;
                break;
            }

            // 2.4 有线但是没找到任何一个满足的则当前就是最终结果
            boolean findNext = false;
            for (var line : lines) {
                if (line.decide(nodeResult)) {
                    currentNode = line.getTo();
                    findNext = true;
                    break;
                }
            }

            if (!findNext) {
                result = nodeResult;
                break;
            }

        }

        // 3. 返回结果
        if (result == null || result.getData() == null) {
            throw new Exception("规则树执行未返回奖品");
        }
        return RaffleAwardEntity.builder().awardId(result.getData().getAwardId()).build();
    }
}
