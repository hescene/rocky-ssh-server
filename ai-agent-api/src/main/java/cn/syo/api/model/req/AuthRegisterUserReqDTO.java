package cn.syo.api.model.req;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 用户注册请求DTO
 * @date 2026-11-10 23:11
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthRegisterUserReqDTO {
    /**
     * 用户名
     */
    private String username;
    /**
     * 密码
     */
    private String password;
}
