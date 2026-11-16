package cn.syo.domain.user.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description Token认证主体
 * @date 2026-11-08 14:58
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthPrincipalDTO {

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 用户名
     */
    private String username;
}
