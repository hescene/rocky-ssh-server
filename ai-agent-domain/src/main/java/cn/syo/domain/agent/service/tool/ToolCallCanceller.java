package cn.syo.domain.agent.service.tool;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @author syo
 * @description 一轮对话被取消时（用户点停止 / SSE 断开），取消该会话下等待客户端结果的工具调用
 */
@Slf4j
@Component
public class ToolCallCanceller {

    @Resource
    private PendingToolCallRegistry pendingToolCallRegistry;

    @Resource
    private ToolCallSender toolCallSender;

    public void cancelBySession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        for (PendingToolCallRegistry.PendingCall call : pendingToolCallRegistry.cancelBySession(sessionId)) {
            toolCallSender.sendCancel(call.clientId(), call.callId());
            log.info("🛑 已取消工具调用: callId={}, sessionId={}", call.callId(), sessionId);
        }
    }
}
