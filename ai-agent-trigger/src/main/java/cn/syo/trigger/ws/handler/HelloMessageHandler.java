package cn.syo.trigger.ws.handler;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import cn.syo.trigger.ws.WsSender;
import cn.syo.types.ws.ctos.Hello;
import cn.syo.types.ws.stoc.Welcome;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
@Component
public class HelloMessageHandler implements IWsMessageHandler{

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private WebSocketProperties webSocketProperties;

    @Resource
    private WsSender wsSender;

    @Override
    public void handleMessage(WebSocketSession session, String payload) {

        Hello hello = null;
        try {
            hello = objectMapper.readValue(payload, Hello.class);
        } catch (JsonProcessingException e) {
            log.error("❌ Hello Message 处理失败：{}", "JSON序列化失败");
        }

        int sessionCount = hello.sessions() == null ? 0 : hello.sessions().size();
        log.info("hello: clientId={}, protocol={}, sessions={}",
                hello.clientId(), hello.protocolVersion(), sessionCount);

        // 回复welcome信息
        wsSender.send(session, new Welcome("rocky-ssh-server/1.0", webSocketProperties.getHeartbeatSeconds()));
    }
}
