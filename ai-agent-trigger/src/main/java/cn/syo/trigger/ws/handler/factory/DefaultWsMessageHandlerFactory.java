package cn.syo.trigger.ws.handler.factory;

import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.trigger.ws.handler.impl.HelloMessageHandler;
import cn.syo.trigger.ws.handler.impl.PongMessageHandler;
import cn.syo.trigger.ws.handler.impl.SessionUpdateMessageHandler;
import cn.syo.trigger.ws.handler.impl.ToolResultMessageHandler;
import cn.syo.trigger.ws.handler.impl.UserMessageHandler;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DefaultWsMessageHandlerFactory {

    @Resource
    private HelloMessageHandler helloMessageHandler;

    @Resource
    private SessionUpdateMessageHandler sessionUpdateMessageHandler;

    @Resource
    private PongMessageHandler pongMessageHandler;

    @Resource
    private UserMessageHandler userMessageHandler;

    @Resource
    private ToolResultMessageHandler toolResultMessageHandler;

    public IWsMessageHandler getWsMessageHandler(String type) {
        return switch (type) {
            case "hello" -> helloMessageHandler;
            case "session_update" -> sessionUpdateMessageHandler;
            case "pong" -> pongMessageHandler;
            case "user_message" -> userMessageHandler;
            case "tool_result", "tool_result_message" -> toolResultMessageHandler;
            default -> null;
        };
    }
}
