package cn.syo.types.ws;

/**
 * @author syo
 * @description WebSocket消息头，v-版本默认为1，type-消息类型，id-消息id
 * @date 2026-10-29 02:15
 */
public record Envelope(int v, String type, String id) {
    // 注意：其他消息并不继承这个消息头，而是由拦截器添加进消息中
}
