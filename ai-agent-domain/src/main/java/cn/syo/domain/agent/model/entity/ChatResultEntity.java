package cn.syo.domain.agent.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

/**
 * @author syo
 * @description 非流式聊天结果
 * @date 2026-10-22 22:52
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ChatResultEntity {
    String appId;
    String agentId;
    String userId;
    String sessionId;
    List<String> outputs;
}
