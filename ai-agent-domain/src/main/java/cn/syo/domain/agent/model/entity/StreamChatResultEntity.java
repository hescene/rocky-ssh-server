package cn.syo.domain.agent.model.entity;

import com.google.adk.events.Event;
import io.reactivex.rxjava3.core.Flowable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 流式聊天结果
 * @date 2026-10-22 22:52
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class StreamChatResultEntity {
    String appId;
    String agentId;
    String userId;
    String sessionId;
    Flowable<Event> event;
}
