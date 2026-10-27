package cn.syo.types.ws.ctos;

public record ToolResultMessage(String callId, boolean ok, String output, Integer exitCode,
                                Boolean approved, String error, long durationMs) {
}
