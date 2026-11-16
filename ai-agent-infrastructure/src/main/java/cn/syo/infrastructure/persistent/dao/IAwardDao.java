package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.Award;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * @author syo
 * @description 奖品表DAO 
 * @date 2026-10-13 15:09
 */
@Mapper
public interface IAwardDao {
    // 查询奖品列表
    List<Award> queryAwardList();
}
