package cn.syo.api.model.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description Agent信息
 * @date 2026-10-23 13:26
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentInfoVO {
    /**
     * AgentAppId
     */
    String agentAppId;
    /**
     * AgentId
     */
    String agentId;
    /**
     * Agent名称
     */
    String agentName;
    /**
     * Agent描述
     */
    String agentDesc;
    /**
     * Agent类型
     */
    String type;
}
