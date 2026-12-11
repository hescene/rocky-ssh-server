package cn.syo.domain.strategy.service.raffle;

import cn.syo.domain.strategy.model.entity.RaffleAwardEntity;
import cn.syo.domain.strategy.model.entity.RaffleFactorEntity;

/**
 * @author syo
 * @description 抽奖策略接口
 * @date 2026-11-18 21:53
 */
public interface IRaffleStrategy {

    /**
     * 抽奖接口
     * @param raffleFactorEntity 抽奖因子
     * @return 抽奖结果
     */
    RaffleAwardEntity performRaffle(RaffleFactorEntity raffleFactorEntity) throws Exception;
}
