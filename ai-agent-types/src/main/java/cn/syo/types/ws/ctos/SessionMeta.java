package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

public record SessionMeta(String sessionKey, String name, String connectionName, String cwd) implements WsMessage {
    @Override
    public String type() {
        return "session-meta";
    }
}


