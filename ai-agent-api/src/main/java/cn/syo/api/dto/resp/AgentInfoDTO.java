package cn.syo.api.dto.resp;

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
public class AgentInfoDTO {
    String agentAppId;
    String agentId;
    String agentName;
    String agentDesc;
    String type;
}
