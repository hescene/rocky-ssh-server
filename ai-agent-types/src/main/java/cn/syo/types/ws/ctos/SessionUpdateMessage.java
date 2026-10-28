package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

import java.util.List;

public record SessionUpdateMessage(List<SessionMetaMessage> sessions) implements WsMessage {
    @Override
    public String type() {
        return "session_update";
    }
}
