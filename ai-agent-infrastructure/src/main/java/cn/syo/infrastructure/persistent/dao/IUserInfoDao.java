package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.UserInfo;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author syo
 * @description 用户信息Dao
 * @date 2026-12-12 16:36
 */
@Mapper
public interface IUserInfoDao {
    /**
     * 创建用户信息条目
     * @param userInfo 用户信息
     */
    void createUserInfo(UserInfo userInfo);

    /**
     * 根据用户ID查询用户信息
     * @param userId 用户ID
     * @return 用户信息
     */
    UserInfo queryUserInfoById(Long userId);

    /**
     * 更新用户信息
     * @param userInfo 用户信息
     * @return 结果
     */
    boolean updateUserInfo(UserInfo userInfo);
}
