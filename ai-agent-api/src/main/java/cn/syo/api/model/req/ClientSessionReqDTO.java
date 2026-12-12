package cn.syo.api.model.req;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 客户端会话请求DTO
 * @date 2026-11-03 22:06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientSessionReqDTO {
    /**
     * appId用于标识一个AgentApp
     */
    String appId;
    /**
     * agentId用于标识一个AgentApp中的一个Agent
     */
    String agentId;
    /**
     * clientId用于标识一个客户端
     */
    String clientId;
}
