package cn.syo.infrastructure.persistent.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * @author syo
 * @description Agent会话历史快照表（24.Agent会话历史持久化）
 * @date 2026-12-27 12:00
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentSessionSnapshot {

    /**
     * 自增主键
     */
    private Long id;

    /**
     * 应用ID（大小写敏感）
     */
    private String appId;

    /**
     * 客户端ID，已含用户身份（大小写敏感）
     */
    private String clientId;

    /**
     * 会话ID（大小写敏感）
     */
    private String sessionId;

    /**
     * 乐观锁版本，每次成功写操作加1
     */
    private Long version;

    /**
     * 会话历史快照内容（JSON）
     */
    private String payload;

    /**
     * 软删除墓碑：0正常 1已删除（禁止复活）
     */
    private Integer deleted;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;
}
