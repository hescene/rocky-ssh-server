package cn.syo.trigger.ws;

import cn.syo.domain.agent.service.tool.ToolCallSender;
import cn.syo.trigger.ws.registry.ClientRegistry;
import cn.syo.types.ws.stoc.CancelMessage;
import cn.syo.types.ws.stoc.ToolCallMessage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @author syo
 * @description ToolCallSender 的 WebSocket 实现
 */
@Slf4j
@Component
public class WsToolCallSender implements ToolCallSender {

    @Resource
    private ClientRegistry clientRegistry;

    @Override
    public boolean sendToolCall(String clientId, ToolCallMessage message) {
        boolean sent = clientRegistry.send(clientId, message);
        if (!sent) {
            log.warn("⚠️ 工具调用下发失败，客户端未连接: clientId={}, callId={}", clientId, message.callId());
        }
        return sent;
    }

    @Override
    public void sendCancel(String clientId, String callId) {
        clientRegistry.send(clientId, new CancelMessage(callId));
    }
}
