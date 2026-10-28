package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;

public record ToolCall(String callId, String sessionKey, String command, int timeoutMs, String reason) implements WsMessage {
    @Override
    public String type() {
        return "tool_call";
    }
}
