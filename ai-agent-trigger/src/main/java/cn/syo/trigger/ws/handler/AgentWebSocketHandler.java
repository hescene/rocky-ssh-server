package cn.syo.trigger.ws.handler;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import cn.syo.domain.agent.service.tool.PendingToolCallRegistry;
import cn.syo.trigger.ws.WsReceiver;
import cn.syo.trigger.ws.registry.ClientRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * @author syo
 * @description 消息钩子处理器，在连接建立后和断开后完成清理和设置工作
 * @date 2026-10-29 02:18
 */
@Slf4j
@Component
public class AgentWebSocketHandler extends TextWebSocketHandler {

    @Resource
    private WsReceiver wsReceiver;

    @Resource
    private WebSocketProperties webSocketProperties;

    @Resource
    private ClientRegistry clientRegistry;

    @Resource
    private PendingToolCallRegistry pendingToolCallRegistry;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        // 入站消息最大 1MB：客户端可能回传很长的命令输出（默认只有 8KB）
        session.setTextMessageSizeLimit(Math.max(1, webSocketProperties.getMaxOutputChars() + 64 * 1024));
        clientRegistry.attach(session);
        log.info("🔔 WS 连接建立: id={}, remote={}", session.getId(), session.getRemoteAddress());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        // 先反查 clientId，detach 之后映射就没了
        String clientId = clientRegistry.clientIdOfSocket(session.getId()).orElse(null);
        clientRegistry.detach(session.getId());
        if (clientId != null) {
            pendingToolCallRegistry.failAllForClient(clientId, "client_offline");
        }
        log.info("🔔 WS 连接关闭: id={}, status={}", session.getId(), status);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        wsReceiver.handleTextMessage(session, message);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.warn("⚠️ WS 传输异常: id={}, reason={}", session.getId(), exception.getMessage());
    }
}
