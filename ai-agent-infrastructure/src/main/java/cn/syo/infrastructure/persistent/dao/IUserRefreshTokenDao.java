package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.UserRefreshToken;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/**
 * @author syo
 * @description UserRefreshTokenDao
 * @date 2026-11-08 00:39
 */
@Mapper
public interface IUserRefreshTokenDao {

    /**
     * 查询用户Token信息
     * @param userId userId
     * @return 用户token信息
     */
    UserRefreshToken queryUserToken(@Param("user_id") Long userId);

    /**
     * 保存用户RefreshToken
     * @param userId userId
     * @param refreshTokenHash refreshTokenHash
     * @param expiresAt localDateTime
     * @return 结果
     */
    int saveRefreshToken(@Param("user_id") Long userId,
                         @Param("refresh_token_hash") String refreshTokenHash,
                         @Param("expires_at") LocalDateTime expiresAt);

    /**
     * 让refreshToken失效
     * @param refreshTokenHash refreshTokenHash
     */
    void revokeRefreshToken(@Param("token_hash") String refreshTokenHash);

    int consumeRefreshToken(@Param("user_id") Long userId,
                            @Param("token_hash") String refreshTokenHash,
                            @Param("now") LocalDateTime now);

    /**
     * 根据TokenHash查询UserRefreshToken
     * @param refreshTokenHash refreshTokenHash
     * @return UserRefreshToken
     */
    UserRefreshToken queryUserRefreshTokenByTokenHash(@Param("token_hash") String refreshTokenHash);
}
