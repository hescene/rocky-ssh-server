package cn.syo.trigger.ws.handler.impl;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.armory.ArmoryService;
import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.types.ws.ctos.CreateAgentMessage;
import cn.syo.types.ws.ctos.HelloMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.concurrent.ThreadPoolExecutor;

@Slf4j
@Component
public class CreateAgentMessageHandler implements IWsMessageHandler {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private ThreadPoolExecutor threadPoolExecutor;

    @Resource
    private ArmoryService armoryService;

    @Resource
    private AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Override
    public void handleMessage(WebSocketSession session, String payload) {

        try {
            final CreateAgentMessage createAgentMessage = objectMapper.readValue(payload, CreateAgentMessage.class);
            if (createAgentMessage == null) {
                log.error("❌ CreateAgentMessage 为空");
                return ;
            }

            AiAgentConfigTableVO aiAgentConfigTableVO = aiAgentAutoConfigProperty.getTables().get("RockySSHAgent");
            // threadPoolExecutor.execute(() -> armoryService.acceptArmoryClientAgents(aiAgentConfigTableVO, createAgentMessage.clientId(), createAgentMessage.model()));

        } catch (JsonProcessingException e) {
            log.error("❌ Hello Message 处理失败：{}", "JSON序列化失败");
        }
    }
}
