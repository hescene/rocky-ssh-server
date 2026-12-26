package cn.syo.trigger.ws.handler.impl;

import cn.syo.trigger.ws.ConnectionTickets;
import cn.syo.domain.agent.service.tool.PendingToolCallRegistry;
import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.types.ws.ctos.ToolResultMessage;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

/**
 * @author syo
 * @description 客户端回传工具执行结果，唤醒等待中的工具调用
 */
@Slf4j
@Component
public class ToolResultMessageHandler implements IWsMessageHandler {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private PendingToolCallRegistry pendingToolCallRegistry;

    @Override
    public void handleMessage(WebSocketSession session, String payload) {
        ToolResultMessage message;
        try {
            message = objectMapper.readValue(payload, ToolResultMessage.class);
        } catch (JacksonException e) {
            log.error("❌ ToolResult 解析失败: {}", e.getMessage());
            return;
        }

        if (message.callId() == null || !pendingToolCallRegistry.complete(
                (String) session.getAttributes().get(ConnectionTickets.CLIENT),
                session.getId(), message)) {
            log.warn("⚠️ 未找到对应的工具调用（可能已超时或已取消）: callId={}", message.callId());
            return;
        }

        log.info("✅ 收到工具结果: callId={}, ok={}, exitCode={}, durationMs={}",
                message.callId(), message.ok(), message.exitCode(), message.durationMs());
    }
}
