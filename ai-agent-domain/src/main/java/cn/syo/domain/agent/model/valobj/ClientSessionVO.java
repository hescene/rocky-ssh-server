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
public class ClientSessionVO {
    String appId;
    String clientId;

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }

        if (!(obj instanceof ClientSessionVO userSession)) {
            return false;
        }

        return appId.equals(userSession.appId) &&
                clientId.equals(userSession.clientId);
    }

    @Override
    public int hashCode() {
        return appId.hashCode() >> 1 +
                clientId.hashCode() >> 1;
    }
}
