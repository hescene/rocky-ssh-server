package cn.syo.api.model.req;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 刷新Token请求
 * @date 2026-11-10 22:29
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthRefreshTokenReqDTO {
    /**
     * 刷新Token
     */
    private String refreshToken;
    /**
     * 客户端ID
     */
    private String clientId;
}
