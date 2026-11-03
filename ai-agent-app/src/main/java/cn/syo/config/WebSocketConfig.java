package cn.syo.config;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import cn.syo.trigger.ws.handler.AgentWebSocketHandler;
import cn.syo.trigger.ws.interceptor.AgentWebSocketHandshakeInterceptor;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * @author syo
 * @description WebSocket处理器和拦截器注册
 * @date 2026-10-29 02:21
 */
@Slf4j
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    @Resource
    private AgentWebSocketHandler webSocketHandler;

    @Resource
    private AgentWebSocketHandshakeInterceptor agentWebSocketHandshakeInterceptor;

    @Resource
    private WebSocketProperties properties;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(webSocketHandler, properties.getPath())
                .addInterceptors(agentWebSocketHandshakeInterceptor)
                .setAllowedOriginPatterns("*");

    }
}
