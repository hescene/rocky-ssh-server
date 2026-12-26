package cn.syo.trigger.ws.handler.impl;

import cn.syo.trigger.ws.ConnectionTickets;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.armory.ArmoryService;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.types.ws.ctos.UpdateAgentMessage;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;
import java.util.concurrent.ThreadPoolExecutor;

@Slf4j
@Component
public class UpdateAgentMessageHandler implements IWsMessageHandler {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private ThreadPoolExecutor threadPoolExecutor;

    @Resource
    private ArmoryService armoryService;

    @Resource
    private AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    private ApplicationContextVisitor applicationContextVisitor;

    @Override
    public void handleMessage(WebSocketSession session, String payload) {

        try {
            final UpdateAgentMessage updateAgentMessage = objectMapper.readValue(payload, UpdateAgentMessage.class);
            if (updateAgentMessage == null) {
                log.error("❌ UpdateAgentMessage 为空");
                return ;
            }
            String clientId = session.getAttributes().get(ConnectionTickets.CLIENT).toString();
            String model = updateAgentMessage.model();

            Object bean = applicationContextVisitor.getBean("RockySSH-" + clientId);
            if (bean != null) {
                applicationContextVisitor.remove("RockySSH-" + clientId);
            }

            AiAgentConfigTableVO aiAgentConfigTableVO = aiAgentAutoConfigProperty.getTables().get("RockySSHAgent");
            // threadPoolExecutor.execute(() -> armoryService
                    // .acceptArmoryClientAgents(aiAgentConfigTableVO, clientId, model));

        } catch (JacksonException e) {
            log.error("❌ Hello Message 处理失败：{}", "JSON序列化失败");
        }
    }
}