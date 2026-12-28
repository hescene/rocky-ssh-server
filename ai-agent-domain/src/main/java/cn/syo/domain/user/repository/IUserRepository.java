package cn.syo.domain.user.repository;

import cn.syo.domain.user.model.entity.UserEntity;
import cn.syo.domain.user.model.entity.UserInfoEntity;

import java.time.LocalDateTime;

/**
 * @author syo
 * @description 用户领域接口
 * @date 2026-11-08 01:30
 */
public interface IUserRepository {

    /**
     * 根据用户名查询用户信息
     * @param username 用户名
     * @return 用户信息
     */
    UserEntity queryUserByUsername(String username);

    /**
     * 更新客户端最后一次见面
     * @param userId 用户Id
     * @param clientId 客户端Id
     */
    void touchDevice(Long userId, String clientId);

    /**
     * 保存RefreshToken
     * @param userId 用户ID
     * @param refreshTokenHash refreshTokenHash
     * @param localDateTime refreshToken过期时间
     * @return 存储结果
     */
    boolean saveRefreshToken(Long userId, String refreshTokenHash, LocalDateTime localDateTime);

    /**
     * 让RefreshToken失效
     * @param refreshTokenHash refreshTokenHash
     */
    void revokeRefreshToken(String refreshTokenHash);

    /**
     * 刷新时原子地作废该用户仍有效的旧令牌。仅成功作废一条记录时允许签发新令牌。
     */
    boolean tryConsumeRefreshToken(Long userId, String refreshTokenHash);

    /**
     * 根据激活的refreshTokenHash查询用户ID
     * @param refreshTokenHash refreshTokenHash
     * @return userId
     */
    Long findUserByActivatedRefreshToken(String refreshTokenHash);

    /**
     * 根据用户ID查询用户信息
     * @param userId userId
     * @return 用户信息
     */
    UserEntity queryUserByUserId(Long userId);

    /**
     * 分配全局递增的持久化用户ID
     * @return 下一个可用 userId
     */
    Long nextUserId();

    /**
     * 插入新用户
     * @param user 用户信息
     */
    void insert(UserEntity user);

    /**
     * 创建用户信息
     * @param user 用户信息
     */
    void createUserInfo(UserInfoEntity user);

    /**
     * 查询用户信息
     * @param userId 用户ID
     * @return 用户信息
     */
    UserInfoEntity queryUserInfo(Long userId);

    /**
     * 更新用户信息
     * @param userInfoEntity 用户信息
     * @return 结果
     */
    boolean updateUserInfo(UserInfoEntity userInfoEntity);
}
