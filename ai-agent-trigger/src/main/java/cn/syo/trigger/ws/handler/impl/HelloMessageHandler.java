package cn.syo.trigger.ws.handler.impl;

import cn.syo.trigger.ws.ConnectionTickets;
import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.trigger.ws.registry.ClientRegistry;
import cn.syo.types.ws.ctos.HelloMessage;
import cn.syo.types.ws.stoc.WelcomeMessage;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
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
        } catch (JacksonException e) {
            log.error("❌ Hello Message 处理失败：{}", "JSON序列化失败");
            return ;
        }

        String client = (String) session.getAttributes().get(ConnectionTickets.CLIENT);
        Long order = (Long) session.getAttributes().get(ConnectionTickets.ORDER);
        if (client == null || order == null || helloMessage.sessions() == null) return;
        // 绑定失败时不能继续：welcome 按 clientId 发送，会误发给现有的新连接
        if (!clientRegistry.bind(client, session, order, helloMessage.sessions())) return;

        int sessionCount = helloMessage.sessions() == null ? 0 : helloMessage.sessions().size();
        log.info("hello: clientId={}, protocol={}, sessions={}",
                client, helloMessage.protocolVersion(), sessionCount);

        // 走注册表发，确保用的是装饰后的 session
        if (!clientRegistry.send(client, new WelcomeMessage("rocky-ssh-server/1.0",
                webSocketProperties.getHeartbeatSeconds()))) {
            log.warn("welcome 发送失败: clientId={}", client);
        }
    }
}
