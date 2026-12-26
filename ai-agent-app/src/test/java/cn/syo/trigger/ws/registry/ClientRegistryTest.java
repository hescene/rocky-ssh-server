package cn.syo.trigger.ws.registry;

import cn.syo.domain.agent.service.tool.PendingToolCallRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ClientRegistryTest {
    private final ClientRegistry registry = new ClientRegistry();

    @BeforeEach void setUp() {
        ReflectionTestUtils.setField(registry, "pending", new PendingToolCallRegistry());
    }

    private WebSocketSession attach(String id) {
        var session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        registry.attach(session);
        return session;
    }

    @Test void lateHelloFromOlderTicketCannotReplaceNewerConnection() throws Exception {
        var older = attach("older");
        var newer = attach("newer");
        assertTrue(registry.bind("client", newer, 2, List.of()));
        assertFalse(registry.bind("client", older, 1, List.of()));
        assertEquals("newer", registry.all().get("client").socketId());
        verify(older).close(any(CloseStatus.class));
        verify(newer, never()).close(any(CloseStatus.class));

        var latest = attach("latest");
        assertTrue(registry.bind("client", latest, 3, List.of()));
        assertEquals("latest", registry.all().get("client").socketId());
        verify(newer).close(any(CloseStatus.class));
    }

    @Test void heartbeatClosesOnlyTheOriginalConnectionWhenStillStale() throws Exception {
        registry.bind("client", attach("old"), 1, List.of());
        var current = attach("current");
        registry.bind("client", current, 2, List.of());

        // 超时设为 -1 表示必然超时：判定后已换新连接，不能关闭
        assertFalse(registry.closeIfStale("client", "old", -1));
        // 仍是同一连接，但 lastSeen 已刷新
        assertFalse(registry.closeIfStale("client", "current", 60_000));
        verify(current, never()).close(any(CloseStatus.class));

        assertTrue(registry.closeIfStale("client", "current", -1));
        verify(current).close(any(CloseStatus.class));
        assertTrue(registry.all().isEmpty());
    }
}
