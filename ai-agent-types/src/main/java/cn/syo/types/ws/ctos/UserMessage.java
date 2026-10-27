package cn.syo.types.ws.ctos;

public record UserMessage(String messageId, String text, String sessionKey, String model) {
}
