package cn.syo.api.model.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * @author syo
 * @description Session信息
 * @date 2026-10-23 13:26
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionInfoRespVO {
    String appId;
    String agentId;
    String userId;
    String sessionId;
    Double lastUpdateTime;
    List<Message> messages;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Message {
        String role;
        String text;
    }
}
