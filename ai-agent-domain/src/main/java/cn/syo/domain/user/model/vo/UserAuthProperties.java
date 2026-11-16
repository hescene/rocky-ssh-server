package cn.syo.domain.user.model.vo;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @author syo
 * @description 用户认证Properties
 * @date 2026-11-08 14:44
 */
@Data
@ConfigurationProperties(prefix = "app.auth")
public class UserAuthProperties {

    /**
     * JWT签名密钥
     */
    private String jwtSecret;

    /**
     * access token 有效期（分钟）
     */
    private int accessMinutes = 30;

    /**
     * refresh token 有效期（天）
     */
    private int refreshDays = 30;

    /**
     * 是否运行自助注册
     */
    private boolean allowRegister = true;
}
