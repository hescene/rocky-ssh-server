package cn.syo.types.ws.stoc;

public record ToolCall(String callId, String sessionKey, String command, int timeoutMs, String reason) {
}
