package cn.syo.domain.strategy.service.raffle;

import cn.syo.domain.strategy.model.entity.RaffleFactorEntity;
import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.entity.RuleMatterEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.armory.IStrategyDispatchService;
import cn.syo.domain.strategy.service.rule.ILogicFilter;
import cn.syo.domain.strategy.service.rule.chain.BeforeRuleChain;
import cn.syo.domain.strategy.service.rule.chain.FilterChain;
import cn.syo.domain.strategy.service.rule.factory.DefaultLogicFactory;
import cn.syo.domain.strategy.service.rule.tree.engine.RuleTreeExecuteEngine;
import cn.syo.domain.user.repository.IUserRepository;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description 默认的抽奖策略实现
 * @date 2026-11-19 00:20
 */
@Service
@Slf4j
public class DefaultRaffleStrategy extends AbstractRaffleStrategy {
    @Resource
    private DefaultLogicFactory logicFactory;

    @Resource
    private BeforeRuleChain beforeRuleChain;

    public DefaultRaffleStrategy(IStrategyRepository repository, IStrategyDispatchService strategyDispatch, IUserRepository userRepository, RuleTreeExecuteEngine ruleTreeExecuteEngine) {
        super(repository, strategyDispatch, userRepository, ruleTreeExecuteEngine);
    }

    @Override
    @SuppressWarnings("all")
    protected RuleActionEntity<RuleActionEntity.RaffleBeforeEntity> doCheckRaffleBeforeLogic(RaffleFactorEntity raffleFactorEntity, String... logics) {

        // 1. 没有前置规则直接放行
        if (logics == null || logics.length == 0) {
            return allowBefore();
        }

        // 2. 构建链式对象
        FilterChain.FilterChainNode<RuleMatterEntity, RuleActionEntity> chainNode = beforeRuleChain.buildChain(List.of(logics));

        // 3. 没有匹配的规则节点则放行
        if (chainNode == null) {
            return allowBefore();
        }

        // 4. 构建matter
        RuleMatterEntity ruleMatterEntity = new RuleMatterEntity();
        ruleMatterEntity.setUserId(raffleFactorEntity.getUserId());
        ruleMatterEntity.setAwardId(raffleFactorEntity.getAwardId());
        ruleMatterEntity.setStrategyId(raffleFactorEntity.getStrategyId());
        ruleMatterEntity.setUseScore(raffleFactorEntity.getUseScore());
        ruleMatterEntity.setRuleModel(DefaultLogicFactory.RuleModel.RULE_BLACKLIST.getCode());

        // 5. 过滤链条
        return chainNode.filter(ruleMatterEntity);
    }

    private RuleActionEntity<RuleActionEntity.RaffleBeforeEntity> allowBefore() {
        return RuleActionEntity.<RuleActionEntity.RaffleBeforeEntity>builder()
                .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                .build();
    }

    @Override
    protected RuleActionEntity<RuleActionEntity.RaffleCenterEntity> doCheckRaffleCenterLogic(RaffleFactorEntity raffleFactorEntity, String... logics) {
        if (logics == null || 0 == logics.length) return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                .build();
        Map<String, ILogicFilter<RuleActionEntity.RaffleCenterEntity>> logicFilterGroup = logicFactory.openLogicFilter();

        RuleActionEntity<RuleActionEntity.RaffleCenterEntity> ruleActionEntity = null;
        for (String ruleModel : logics) {
            ILogicFilter<RuleActionEntity.RaffleCenterEntity> logicFilter = logicFilterGroup.get(ruleModel);
            if (logicFilter == null) {
                log.warn("未找到中置规则 {} 对应的过滤器，跳过该规则", ruleModel);
                continue;
            }
            RuleMatterEntity ruleMatterEntity = new RuleMatterEntity();
            ruleMatterEntity.setUserId(raffleFactorEntity.getUserId());
            ruleMatterEntity.setAwardId(raffleFactorEntity.getAwardId());
            ruleMatterEntity.setStrategyId(raffleFactorEntity.getStrategyId());
            ruleMatterEntity.setRuleModel(ruleModel);
            ruleActionEntity = logicFilter.filter(ruleMatterEntity);
            // 非放行结果则顺序过滤
            log.info("抽奖中规则过滤 userId: {} ruleModel: {} code: {} info: {}", raffleFactorEntity.getUserId(), ruleModel, ruleActionEntity.getCode(), ruleActionEntity.getInfo());
            if (!RuleLogicCheckTypeVO.ALLOW.getCode().equals(ruleActionEntity.getCode())) return ruleActionEntity;
        }

        if (ruleActionEntity == null) {
            return RuleActionEntity.<RuleActionEntity.RaffleCenterEntity>builder()
                    .code(RuleLogicCheckTypeVO.ALLOW.getCode())
                    .info(RuleLogicCheckTypeVO.ALLOW.getInfo())
                    .build();
        }
        return ruleActionEntity;
    }
}
