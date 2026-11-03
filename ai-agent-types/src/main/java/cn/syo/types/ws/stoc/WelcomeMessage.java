package cn.syo.types.ws.stoc;

import cn.syo.types.ws.WsMessage;
/**
 * @author syo
 * @description 当客户端发送Hello消息后服务端回复的Welcome消息
 * @date 2026-10-29 02:17
 */
public record WelcomeMessage(String serverVersion, int heartbeatSec) implements WsMessage {
    @Override
    public String type() {
        return "welcome";
    }
}