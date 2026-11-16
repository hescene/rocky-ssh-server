package cn.syo.infrastructure.persistent.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * @author syo
 * @description 用户设备
 * @date 2026-11-07 20:40
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserDevice {
    /**
     * 设备ID
     */
    private Long id;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 客户端ID
     */
    private String clientId;

    /**
     * 最后使用时间
     */
    private Date lastSeen;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;
}
