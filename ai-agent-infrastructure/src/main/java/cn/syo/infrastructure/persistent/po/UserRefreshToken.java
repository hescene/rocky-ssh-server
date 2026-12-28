package cn.syo.infrastructure.persistent.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Date;

/**
 * @author syo
 * @description 用户Token凭证刷新表
 * @date 2026-11-07 20:42
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserRefreshToken {
    /**
     * 用户Token自增ID
     */
    private Long id;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     *  token
     */
    private String tokenHash;

    /**
     * 与签发和写入时的 LocalDateTime 保持一致，避免 JDBC 读取时额外转换时区。
     */
    private LocalDateTime expiresAt;

    /**
     * 凭证吊销软标记：0-有效，1-无效
     */
    private Short revoked;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;
}
