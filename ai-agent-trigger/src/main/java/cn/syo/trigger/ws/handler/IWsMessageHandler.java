package cn.syo.trigger.ws.handler;

import org.springframework.web.socket.WebSocketSession;

public interface IWsMessageHandler {
    void handleMessage(WebSocketSession session, String payload);
}
