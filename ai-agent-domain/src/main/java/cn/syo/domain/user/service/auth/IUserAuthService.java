package cn.syo.domain.user.service.auth;

import cn.syo.domain.user.model.dto.AuthResultDTO;

/**
 * @author syo
 * @description 用户登录认证服务接口
 * @date 2026-11-08 15:17
 */
public interface IUserAuthService {

    /**
     * 用户名密码登录
     * @param username 用户名
     * @param password 密码
     * @param clientId 客户端ID
     * @return 登录结果
     */
    AuthResultDTO login(String username, String password, String clientId);

    /**
     * 刷新访问Token
     * @param refreshToken refreshToken
     * @param clientId clientId
     * @return 刷新结果
     */
    AuthResultDTO refresh(String refreshToken, String clientId);

    /**
     * 登出（让refreshToken失效，只能重新使用账号密码登录）
     * @param refreshToken refreshToken
     */
    void logout(String refreshToken);

    /**
     * 注册并登录
     * @param username 用户名
     * @param password 密码
     * @return 认证结果
     */
    AuthResultDTO register(String username, String password);
}
