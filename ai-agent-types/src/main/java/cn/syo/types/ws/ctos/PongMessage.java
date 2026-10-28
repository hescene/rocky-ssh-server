package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

public record PongMessage(long ts) implements WsMessage {
    @Override
    public String type() {
        return "pong";
    }
}
