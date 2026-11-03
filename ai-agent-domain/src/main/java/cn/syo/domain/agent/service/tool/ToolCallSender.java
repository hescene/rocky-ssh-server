package cn.syo.domain.agent.service.tool;

import cn.syo.types.ws.stoc.ToolCallMessage;

/**
 * @author syo
 * @description 服务端向客户端下发工具调用/取消的通道，实现由 WebSocket 层提供
 */
public interface ToolCallSender {

    boolean sendToolCall(String clientId, ToolCallMessage message);

    void sendCancel(String clientId, String callId);
}
