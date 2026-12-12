package cn.syo.api.model.req;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 用户登录DTO
 * @date 2026-11-10 22:15
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthLoginUserReqDTO {
    /**
     * 用户名
     */
    private String username;
    /**
     * 密码
     */
    private String password;

    /**
     * 客户端ID
     */
    private String clientId;
}
