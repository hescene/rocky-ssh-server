package cn.syo.infrastructure.persistent.dao;

import cn.syo.domain.user.model.entity.UserEntity;
import cn.syo.infrastructure.persistent.po.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * @author syo
 * @description UserDao
 * @date 2026-11-08 00:16
 */
@Mapper
public interface IUserDao {

    /**
     * 根据用户名查询用户信息
     * @param username 用户名
     * @return 用户Po
     */
    User queryUserByUsername(@Param("username") String username);

    /**
     * 根据用户Id查询用户信息
     * @param userId userId
     * @return UserEntity
     */
    User queryUserByUserId(@Param("user_id") Long userId);

    /**
     * 查询当前已存在的最大 userId
     * @return 最大 userId，空表返回 null
     */
    Long queryMaxUserId();

    /**
     * 插入新用户
     * @param newUser 用户信息
     */
    void insert(User newUser);
}
