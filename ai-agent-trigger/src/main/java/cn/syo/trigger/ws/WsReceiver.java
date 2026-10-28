package cn.syo.trigger.ws;

import cn.syo.trigger.ws.handler.factory.DefaultWsMessageHandlerFactory;
import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.trigger.ws.registry.ClientRegistry;
import cn.syo.types.ws.Envelope;
import cn.syo.types.ws.WsMessage;
import cn.syo.types.ws.stoc.ServerErrorMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
@Component
public class WsReceiver {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private WsSender wsSender;

    @Resource
    private ClientRegistry clientRegistry;

    @Resource
    private DefaultWsMessageHandlerFactory defaultWsMessageHandlerFactory;

    public void handleTextMessage(WebSocketSession session, TextMessage message) {
        // 负载是json字符串
        String payload = message.getPayload();

        // 1. 获取头
        Envelope envelope = null;
        try {
            envelope = objectMapper.readValue(payload, Envelope.class);
        } catch (Exception e) {
            log.error("⚠️ 非法帧，已忽略。{}", abbreviate(payload));
            return ;
        }

        // 2. 判断协议
        if (envelope == null) {
            log.warn("⚠️ 非法帧，已忽略。{}", payload);
            return;
        }

        if (envelope.v() != WsMessage.VERSION) {
            log.warn("⚠️ 协议版本不符，已忽略: v={}, client={}", envelope.v(), session.getId());
            return;
        }

        try {
            IWsMessageHandler wsMessageHandler = defaultWsMessageHandlerFactory.getWsMessageHandler(envelope.type());

            if (wsMessageHandler == null) {
                log.warn("⚠️ 未知消息类型!已忽略。");
                return;
            }

            wsMessageHandler.handleMessage(session, payload);
            // 每次消息处理都更新一下心跳
            clientRegistry.touch(session);

        } catch (Exception e) {
            log.error("❌ 处理 {} 失败", envelope.type(), e);
            wsSender.send(session, new ServerErrorMessage("internal_error", "服务端处理失败"));
        }
    }

    private String abbreviate(String text) {
        return text.length() <= 200 ? text : text.substring(0, 200) + "...";
    }
}
