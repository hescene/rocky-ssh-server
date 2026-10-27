package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;

public record Welcome(String serverVersion, int heartbeatSec) implements WsMessage {
    @Override
    public String type() {
        return "welcome";
    }
}
