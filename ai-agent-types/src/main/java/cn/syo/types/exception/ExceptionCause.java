package cn.syo.types.exception;

import lombok.Data;

/**
 * @author syo
 * @description 异常信息
 * @date 2026-11-08 01:26
 */
public enum ExceptionCause {

    // 通用
    INVALID_VALUE_ERROR("100", "无效值错误"),
    MODEL_URL_NOT_ALLOWED("101", "模型服务地址不合法或不允许访问"),
    MODEL_ASSEMBLY_FAILED("102", "模型初始化失败，请检查模型和工具配置后重试"),

    // 登录
    AUTH_SERVICE_ERROR("200", "认证服务出错"),
    USERNAME_PASSWORD_ERROR("201", "用户名或密码错误"),
    TOKEN_SERVICE_ERROR("202", "Token服务不可用"),
    TOKEN_EXPIRES_ERROR("203", "登录已过期，请重新登录"),
    USER_ACCOUNT_DISABLE("204", "用户账号不可用"),

    // 注册
    REGISTER_CLOSED("300", "注册已关闭"),
    USERNAME_UNFAIR("301", "用户名长度需要 6-20之间，且需要以字母开头"),
    PASSWORD_UNFAIR("302", "密码至少8位，需要包含数字、大写字母、小写字母、特殊符号中的两类"),
    USERNAME_EXIST_ERROR("303", "用户名已经存在"),



    // 用户相关
    USER_INFO_NOT_FOUND("400", "用户信息不存在")
    ;


    // 定义
    private String code;
    private String msg;

    ExceptionCause(String code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    public String code() {
        return this.code;
    }

    public String msg() {
        return this.msg;
    }
}
