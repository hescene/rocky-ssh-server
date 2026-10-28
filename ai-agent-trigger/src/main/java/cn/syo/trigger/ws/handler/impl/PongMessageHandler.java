package cn.syo.trigger.ws.handler.impl;

import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.trigger.ws.registry.ClientRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.checkerframework.checker.units.qual.C;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
@Component
public class PongMessageHandler implements IWsMessageHandler {

    @Resource
    private ClientRegistry clientRegistry;

    @Override
    public void handleMessage(WebSocketSession session, String payload) {
        // pong 的 ts 目前没有业务用途（将来可算 RTT），收到即视为存活
        clientRegistry.touch(session);
    }
}
