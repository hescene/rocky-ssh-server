package cn.syo.domain.user.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 认证结果DTO
 * @date 2026-11-08 01:14
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResultDTO {
    /**
     * 访问Token
     */
    private String accessToken;

    /**
     * 刷新Token
     */
    private String refreshToken;

    /**
     * Token过期时间
     */
    private Long expiresIn;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 用户名
     */
    private String username;
}
