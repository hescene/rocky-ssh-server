package cn.syo.types.ws.ctos;

import cn.syo.types.ws.WsMessage;

public record ToolResultMessage(String callId, boolean ok, String output, Integer exitCode,
                                Boolean approved, String error, long durationMs) implements WsMessage {
    @Override
    public String type() {
        return "tool-result-message";
    }
}
