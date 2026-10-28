package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;

public record CancelMessage(String callId) implements WsMessage {
    @Override
    public String type() {
        return "cancel";
    }
}
