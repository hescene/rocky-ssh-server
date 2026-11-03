package cn.syo.api.dto.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description Session信息
 * @date 2026-10-23 13:26
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionInfoRespDTO {
    String appId;
    String agentId;
    String userId;
    String sessionId;
    Double lastUpdateTime;
}
