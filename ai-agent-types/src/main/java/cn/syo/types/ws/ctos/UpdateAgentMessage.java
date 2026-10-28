package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

public record UpdateAgentMessage(String clientId, String model) implements WsMessage {
    @Override
    public String type() {
        return "update_agent";
    }
}
