package cn.syo.trigger.ws.handler.impl;

import cn.syo.trigger.ws.ConnectionTickets;
import cn.syo.domain.agent.service.IChatService;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.trigger.ws.handler.IWsMessageHandler;
import cn.syo.types.ws.ctos.UserMessage;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.google.adk.runner.Runner;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.concurrent.ThreadPoolExecutor;

@Slf4j
@Component
public class UserMessageHandler implements IWsMessageHandler {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private ThreadPoolExecutor threadPoolExecutor;   // 复用你现有的线程池

    @Resource
    private IChatService chatService;

    @Resource
    private ApplicationContextVisitor applicationContextVisitor;

    @Override
    public void handleMessage(WebSocketSession session, String payload) {


        try {
            // 获取发来的信息
            final UserMessage userMessage = objectMapper.readValue(payload, UserMessage.class);
            if (userMessage == null) {
                log.warn("⚠️ UserMessage为空，处理失败。");
                return ;
            }

            // 在线程池中起服务，不阻碍WebSocket线程
            threadPoolExecutor.execute(() -> {
                // TODO这里在每个client空间里启动对应的Runner进行
                Runner runner = (Runner) applicationContextVisitor.getBean("RockySSH-" + session.getAttributes().get(ConnectionTickets.CLIENT).toString());
                
            });


        } catch (JacksonException e) {
            log.error("❌ Hello Message 处理失败：{}", "JSON序列化失败");
            return ;
        }
    }
}
