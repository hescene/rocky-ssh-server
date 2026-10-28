package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;

public record PingMessage(long ts) implements WsMessage {
    @Override
    public String type() {
        return "ping";
    }
}
