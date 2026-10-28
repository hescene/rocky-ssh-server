package cn.syo.trigger.ws.handler.impl;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.trigger.ws.registry.ClientRegistry;
import cn.syo.types.ws.ctos.HelloMessage;
import cn.syo.types.ws.stoc.WelcomeMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
@Component
public class HelloMessageHandler implements IWsMessageHandler {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private WebSocketProperties webSocketProperties;

    @Resource
    private ClientRegistry clientRegistry;

    @Override
    public void handleMessage(WebSocketSession session, String payload) {

        HelloMessage helloMessage = null;
        try {
            helloMessage = objectMapper.readValue(payload, HelloMessage.class);
        } catch (JsonProcessingException e) {
            log.error("❌ Hello Message 处理失败：{}", "JSON序列化失败");
            return ;
        }

        clientRegistry.bind(helloMessage.clientId(), session, helloMessage.sessions());

        int sessionCount = helloMessage.sessions() == null ? 0 : helloMessage.sessions().size();
        log.info("hello: clientId={}, protocol={}, sessions={}",
                helloMessage.clientId(), helloMessage.protocolVersion(), sessionCount);

        // 走注册表发，确保用的是装饰后的 session
        if (!clientRegistry.send(helloMessage.clientId(), new WelcomeMessage("rocky-ssh-server/1.0",
                webSocketProperties.getHeartbeatSeconds()))) {
            log.warn("welcome 发送失败: clientId={}", helloMessage.clientId());
        }
    }
}
