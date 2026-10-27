package cn.syo.domain.agent.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 会话空间，每个会话空间会有多个会话
 * @date 2026-10-22 22:53
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSessionVO {
    String agentAppId;
    String agentId;
    String userId;

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }

        if (!(obj instanceof UserSessionVO userSession)) {
            return false;
        }

        return agentAppId.equals(userSession.agentAppId) &&
                agentId.equals(userSession.agentId) &&
                userId.equals(userSession.userId);
    }

    @Override
    public int hashCode() {
        return agentAppId.hashCode() >> 1 +
                agentId.hashCode() << 1 +
                userId.hashCode() >> 1;
    }
}
