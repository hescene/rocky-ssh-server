package cn.syo.trigger.ws;

import cn.syo.types.ws.WsMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Component
public class WsSender {

    @Resource
    private ObjectMapper objectMapper;

    public void send(WebSocketSession session, WsMessage message) {
        if (session == null || !session.isOpen()) {
            log.warn("⚠️ 会话已关闭，跳过发送: type={}", message.type());
        }

        try {
            ObjectNode node =  objectMapper.valueToTree(message);
            node.put("v", WsMessage.VERSION);
            node.put("type", message.type());
            node.put("id", UUID.randomUUID().toString());
            if (session != null) {
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(node)));
            }
        } catch (IOException e) {
            // 对端已断开是常态，不值得 ERROR
            log.debug("⚠️ 发送失败（连接可能已关闭）: type={}, reason={}", message.type(), e.getMessage());
        } catch (Exception e) {
            log.error("❌ 序列化失败: type={}", message.type(), e);
        }
    }
}