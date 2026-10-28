package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;

public record WelcomeMessage(String serverVersion, int heartbeatSec) implements WsMessage {
    @Override
    public String type() {
        return "welcome";
    }
}
