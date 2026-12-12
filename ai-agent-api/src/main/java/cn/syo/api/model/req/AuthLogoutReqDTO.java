package cn.syo.api.model.req;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 用户登出请求DTO
 * @date 2026-11-10 23:05
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthLogoutReqDTO {
    /**
     * 刷新Token
     */
    private String refreshToken;
}
