package cn.syo.types.ws;

// 所有消息的外壳
public record Envelope(int v, String type, String id) {

}
