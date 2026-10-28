package cn.syo.trigger.ws.handler.factory;

import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.trigger.ws.handler.impl.PongMessageHandler;
import cn.syo.trigger.ws.handler.impl.SessionUpdateMessageHandler;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DefaultWsMessageHandlerFactory {

    @Resource
    private IWsMessageHandler helloMessageHandler;

    @Resource
    private SessionUpdateMessageHandler sessionUpdateMessageHandler;

    @Resource
    private PongMessageHandler pongMessageHandler;

    public IWsMessageHandler getWsMessageHandler(String type) {
        return switch (type) {
            case "hello" -> helloMessageHandler;
            case "session_update" -> sessionUpdateMessageHandler;
            case "pong" -> pongMessageHandler;
            default -> null;
        };
    }
}
