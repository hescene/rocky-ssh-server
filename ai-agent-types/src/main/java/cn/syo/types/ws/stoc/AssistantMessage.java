package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;

public record AssistantMessage(String messageId, String text, String replyTo) implements WsMessage {
    @Override
    public String type() {
        return "assistant-message";
    }
}
