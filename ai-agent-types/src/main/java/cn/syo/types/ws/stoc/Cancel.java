package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;

public record Cancel(String callId) implements WsMessage {
    @Override
    public String type() {
        return "cancel";
    }
}
