package cn.syo.trigger.ws.interceptor;

import cn.syo.trigger.ws.ConnectionTickets;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

@Component
public class AgentWebSocketHandshakeInterceptor implements HandshakeInterceptor {

    private final ConnectionTickets tickets;

    public AgentWebSocketHandshakeInterceptor(ConnectionTickets tickets) {
        this.tickets = tickets;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Map<String, Object> attributes) throws Exception {
        String code = UriComponentsBuilder.fromUri(request.getURI()).build()
                .getQueryParams().getFirst("ticket");
        ConnectionTickets.Ticket ticket = tickets.consume(code);
        if (ticket == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        attributes.put(ConnectionTickets.CLIENT, ticket.client());
        attributes.put(ConnectionTickets.ORDER, ticket.order());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Exception exception) {
        // 被拦截或放行都会走这，这里不做任何事情
    }
}
