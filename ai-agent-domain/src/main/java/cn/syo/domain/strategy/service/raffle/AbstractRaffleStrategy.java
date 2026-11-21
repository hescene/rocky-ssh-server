package cn.syo.domain.strategy.service.raffle;

import cn.syo.domain.strategy.model.entity.RaffleAwardEntity;
import cn.syo.domain.strategy.model.entity.RaffleFactorEntity;
import cn.syo.domain.strategy.model.entity.RuleActionEntity;
import cn.syo.domain.strategy.model.vo.RuleLogicCheckTypeVO;
import cn.syo.domain.strategy.model.vo.StrategyAwardRuleModels;
import cn.syo.domain.strategy.repository.IStrategyRepository;
import cn.syo.domain.strategy.service.armory.IStrategyDispatchService;
import cn.syo.domain.strategy.service.rule.factory.DefaultLogicFactory;
import cn.syo.domain.user.repository.IUserRepository;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import java.util.List;
import java.util.Objects;

/**
 * @author syo
 * @description 抽象抽奖接口，模版模式，抽象类实现主要逻辑，子类实现具体逻辑
 * @date 2026-11-18 22:03
 */
@Slf4j
public abstract class AbstractRaffleStrategy implements IRaffleStrategy {

    protected final IStrategyDispatchService strategyDispatchService;
    protected final IStrategyRepository strategyRepository;
    protected final IUserRepository userRepository;

    // 通过子类构造函数注入
    public AbstractRaffleStrategy(IStrategyRepository repository, IStrategyDispatchService strategyDispatch, IUserRepository userRepository) {
        this.strategyRepository = repository;
        this.strategyDispatchService = strategyDispatch;
        this.userRepository = userRepository;
    }

    /**
     * 抽奖前过滤（由子类实现）
     * @param raffleFactorEntity 抽奖因子
     * @param logics 规则（需要查询数据库的到）
     * @return 过滤结果
     */
    protected abstract RuleActionEntity<RuleActionEntity.RaffleBeforeEntity> doCheckRaffleBeforeLogic
        (RaffleFactorEntity raffleFactorEntity, String... logics);

    /**
     * 抽奖中过滤（由子类实现）
     * @param raffleFactorEntity 抽奖因子
     * @param logics 规则（需要查询数据库的到）
     * @return 过滤结果
     */
    protected abstract RuleActionEntity<RuleActionEntity.RaffleCenterEntity> doCheckRaffleCenterLogic
        (RaffleFactorEntity raffleFactorEntity, String... logics);

    @Override
    public RaffleAwardEntity performRaffle(RaffleFactorEntity raffleFactorEntity) {
        // 1. 校验参数
        Long userId = raffleFactorEntity.getUserId();
        Integer strategyId = raffleFactorEntity.getStrategyId();

        if (Objects.equals(userId, null) || userRepository.queryUserByUserId(userId) == null) {
            log.error("抽奖的用户ID不能为空");
            return null;
        }

        if (Objects.equals(strategyId, null)) {
            log.error("抽奖的策略ID不能为空");
            return null;
        }

        List<String> ruleModels = strategyRepository.queryStrategyRuleModels(strategyId);

        Integer awardId = null;
        if (!CollectionUtils.isEmpty(ruleModels)) {
            log.info("strategy:{}有前置抽奖过滤器", strategyId);
            var ruleActionEntity = doCheckRaffleBeforeLogic(raffleFactorEntity, ruleModels.toArray(new String[0]));

            // 如果需要接管则
            if (ruleActionEntity != null && ruleActionEntity.getCode().equalsIgnoreCase(RuleLogicCheckTypeVO.TAKE_OVER.getCode())) {
                if (DefaultLogicFactory.RuleModel.RULE_BLACKLIST.getCode().equals(ruleActionEntity.getRuleModel())) {
                    // 黑名单返回固定的奖品ID
                    return RaffleAwardEntity.builder()
                            .awardId(ruleActionEntity.getData().getAwardId())
                            .build();
                } else if (DefaultLogicFactory.RuleModel.RULE_WIGHT.getCode().equals(ruleActionEntity.getRuleModel())) {
                    // 权重根据返回的信息进行抽奖
                    RuleActionEntity.RaffleBeforeEntity raffleBeforeEntity = ruleActionEntity.getData();
                    String ruleWeightValueKey = raffleBeforeEntity.getRuleWeightKey();
                    awardId = strategyDispatchService.getRandomAwardId(strategyId, ruleWeightValueKey);
                }
            }
        }

        // 4. 默认抽奖流程
        if (awardId == null) {
            awardId = strategyDispatchService.getRandomAwardId(strategyId);
        }
        raffleFactorEntity.setAwardId(awardId);

        // 5. 中置校验
        StrategyAwardRuleModels awardRuleModels = strategyRepository.queryStrategyAwardRuleModels(strategyId, awardId);
        String[] centerRulesModes = awardRuleModels.getCenterRulesModes();
        var raffleCenterEntityRuleActionEntity = doCheckRaffleCenterLogic(raffleFactorEntity, centerRulesModes);
        // 被中置校验则走兜底
        if (raffleCenterEntityRuleActionEntity != null
                && raffleCenterEntityRuleActionEntity.getCode().equalsIgnoreCase(RuleLogicCheckTypeVO.TAKE_OVER.getCode())) {
            log.info("【临时日志】中奖中规则拦截，通过抽奖后规则 rule_luck_award 走兜底奖励。");
            return RaffleAwardEntity.builder()
                    .awardDesc("中奖中规则拦截，通过抽奖后规则 rule_luck_award 走兜底奖励。")
                    .build();
        }

        return RaffleAwardEntity.builder()
                .awardId(awardId)
                .build();
    }
}
