package cn.syo.trigger.ws.handler;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DefaultWsMessageHandlerFactory {

    @Resource
    private IWsMessageHandler helloMessageHandler;

    public IWsMessageHandler getWsMessageHandler(String type) {
        return switch (type) {
            case "hello" -> helloMessageHandler;
            default -> throw new IllegalStateException("Unexpected value: " + type);
        };
    }
}
