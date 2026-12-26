package cn.syo.trigger.ws;

import cn.syo.trigger.ws.interceptor.AgentWebSocketHandshakeInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import java.net.URI;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HandshakeTest {
    @Test void acceptsOnlyFreshTicketsAndBindsAuthenticatedIdentity() throws Exception {
        var tickets = new ConnectionTickets();
        var interceptor = new AgentWebSocketHandshakeInterceptor(tickets);
        var request = mock(ServerHttpRequest.class);
        var response = mock(ServerHttpResponse.class);
        var handler = mock(WebSocketHandler.class);
        var attributes = new HashMap<String, Object>();
        when(request.getURI()).thenReturn(URI.create("https://example.org/ws/agent?token=legacy"));
        assertFalse(interceptor.beforeHandshake(request, response, handler, attributes));
        assertTrue(attributes.isEmpty());
        when(request.getURI()).thenReturn(URI.create("https://example.org/ws/agent?ticket=" + tickets.issue("device-1")));
        assertTrue(interceptor.beforeHandshake(request, response, handler, attributes));
        assertEquals("device-1", attributes.get(ConnectionTickets.CLIENT));
        assertFalse(interceptor.beforeHandshake(request, response, handler, new HashMap<>()));
        verify(response, times(2)).setStatusCode(HttpStatus.UNAUTHORIZED);
    }
}
