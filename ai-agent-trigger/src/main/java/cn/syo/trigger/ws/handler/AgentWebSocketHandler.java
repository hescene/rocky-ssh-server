package cn.syo.trigger.ws.handler;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import cn.syo.trigger.ws.WsReceiver;
import cn.syo.trigger.ws.registry.ClientRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Slf4j
@Component
public class AgentWebSocketHandler extends TextWebSocketHandler {

    @Resource
    private WsReceiver wsReceiver;

    @Resource
    private WebSocketProperties webSocketProperties;

    @Resource
    private ClientRegistry clientRegistry;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        // 入站消息最大 1MB：客户端可能回传很长的命令输出（默认只有 8KB）
        session.setTextMessageSizeLimit(Math.max(1, webSocketProperties.getMaxOutputChars() + 64 * 1024));
        clientRegistry.attach(session);
        log.info("🔔 WS 连接建立: id={}, remote={}", session.getId(), session.getRemoteAddress());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        clientRegistry.detach(session.getId());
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
