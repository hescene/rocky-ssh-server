package cn.syo.trigger.ws.handler;

import cn.syo.trigger.ws.WsReceiver;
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

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        log.info("🔔 WS 连接建立: id={}, remote={}", session.getId(), session.getRemoteAddress());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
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
