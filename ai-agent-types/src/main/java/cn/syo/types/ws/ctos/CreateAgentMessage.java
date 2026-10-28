package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

public record CreateAgentMessage(String clientId, String model) implements WsMessage {
    @Override
    public String type() {
        return "create_agent";
    }
}
