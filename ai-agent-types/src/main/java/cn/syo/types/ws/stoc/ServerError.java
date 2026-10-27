package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;

public record ServerError(String code, String message) implements WsMessage {
    @Override
    public String type() {
        return "server-error";
    }
}
