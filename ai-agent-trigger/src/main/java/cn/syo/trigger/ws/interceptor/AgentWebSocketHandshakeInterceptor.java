package cn.syo.trigger.ws.interceptor;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import com.google.adk.web.websocket.WebSocketConfig;
import io.netty.util.internal.StringUtil;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

@Slf4j
@Component
public class AgentWebSocketHandshakeInterceptor implements HandshakeInterceptor {

    @Resource
    private WebSocketProperties webSocketProperties;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Map<String, Object> attributes) throws Exception {
        String expectedToken = webSocketProperties.getToken();

        // 服务端未配置token则按照开发者模式开发
        if (StringUtil.isNullOrEmpty(expectedToken)) {
            log.warn("⚠️ agent.ws.token 未配置，WebSocket 鉴权处于关闭状态，请仅用于本地开发");
            return true;
        }

        // 获取传入的token
        String token = UriComponentsBuilder.fromUri(request.getURI()).build()
                .getQueryParams().getFirst("token");

        if (StringUtil.isNullOrEmpty(token) || !token.equals(expectedToken)) {
            log.warn("⚠️ WebSocket 握手被拒: token 不匹配, remote={}", request.getRemoteAddress());
            if (response instanceof org.springframework.http.server.ServletServerHttpResponse servletResponse) {
                servletResponse.getServletResponse().setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            }
            return false;
        }

        attributes.put("authenticated", true);
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Exception exception) {
        // 被拦截或放行都会走这，这里不做任何事情
    }
}
