package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

import java.util.List;

public record Hello(int protocolVersion, String clientId, List<SessionMeta> sessions) implements WsMessage {
    @Override
    public String type() {
        return "hello";
    }
}
