package cn.syo.trigger.ws.handler;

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

    public IWsMessageHandler getWsMessageHandler(String type) {
        return switch (type) {
            case "hello" -> helloMessageHandler;
            case "session-update" -> sessionUpdateMessageHandler;
            default -> null;
        };
    }
}
