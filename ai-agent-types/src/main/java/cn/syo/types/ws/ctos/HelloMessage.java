package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

import java.util.List;

public record HelloMessage(int protocolVersion, String clientId, List<SessionMetaMessage> sessions) implements WsMessage {
    @Override
    public String type() {
        return "hello";
    }
}
