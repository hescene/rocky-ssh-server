package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

public record UserMessage(String clientId, String messageId, String text, String sessionKey, String model) implements WsMessage {
    @Override
    public String type() {
        return "user_message";
    }
}
