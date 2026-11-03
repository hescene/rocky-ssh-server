package cn.syo.types.ws;

/**
 * @author syo
 * @description WebSocket消息，用于标识消息的类型
 * @date 2026-10-29 02:16
 */
public interface WsMessage {
    int VERSION = 1;
    String type();
}
