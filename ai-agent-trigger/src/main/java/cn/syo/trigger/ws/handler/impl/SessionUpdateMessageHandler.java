package cn.syo.trigger.ws.handler.impl;

import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.trigger.ws.registry.ClientRegistry;
import cn.syo.types.ws.ctos.SessionUpdateMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
@Component
public class SessionUpdateMessageHandler implements IWsMessageHandler {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private ClientRegistry clientRegistry;

    @Override
    public void handleMessage(WebSocketSession session, String payload) {
        try {
            SessionUpdateMessage update = objectMapper.readValue(payload, SessionUpdateMessage.class);
            boolean result = clientRegistry.updateSessions(session, update.sessions());
            if (result) {
                log.info("✅ session-update success: socketId={}, sessions={}",
                        session.getId(), update.sessions() == null ? 0 : update.sessions().size());
            } else {
                log.warn("⚠️ session-update fail: socketId={}, sessions={}",
                        session.getId(), update.sessions() == null ? 0 : update.sessions().size());
            }
        } catch (Exception e) {
            log.warn("❌ session-update 解析失败", e);
        }
    }
}