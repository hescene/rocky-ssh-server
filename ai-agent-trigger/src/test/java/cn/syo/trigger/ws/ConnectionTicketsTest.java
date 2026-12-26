package cn.syo.trigger.ws;

import cn.syo.domain.agent.service.tool.PendingToolCallRegistry;
import cn.syo.types.ws.ctos.ToolResultMessage;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class ConnectionTicketsTest {
    @Test void ticketsExpireAndCannotBeReplayed() {
        var clock = new Clock() {
            long now;
            public Instant instant() { return Instant.ofEpochMilli(now); }
            public ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(ZoneId zone) { throw new UnsupportedOperationException(); }
        };
        var store = new ConnectionTickets(clock);
        assertNull(store.consume(null));
        String ticket = store.issue("a");
        var first = store.consume(ticket);
        assertEquals("a", first.client());
        assertNull(store.consume(ticket));
        ticket = store.issue("b");
        clock.now = 30000;
        assertNull(store.consume(ticket));
        assertTrue(store.consume(store.issue("a")).order() > first.order());
    }

    @Test void requireLoginAndSeparateUsers() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> ClientIdentity.required("device"));
        assertNotEquals(ClientIdentity.key("device", 1L), ClientIdentity.key("device", 2L));
        assertNotEquals(ClientIdentity.key("device-1", null), ClientIdentity.key("device", 1L));
    }

    @Test void onlyOriginalSocketAndClientCanCompleteOnce() {
        var pending = new PendingToolCallRegistry();
        var future = pending.register("call", "client", "chat");
        var result = new ToolResultMessage("call", true, "ok", 0, true, null, 1);
        assertFalse(pending.complete("client", "s", result));
        assertTrue(pending.bindSocket("call", "client", "s"));
        assertFalse(pending.complete("another", "s", result));
        assertFalse(pending.complete("client", "old", result));
        pending.failAllForSocket("old", "closed");
        assertFalse(future.isDone());
        assertTrue(pending.complete("client", "s", result));
        assertSame(result, future.join());
        assertFalse(pending.complete("client", "s", result));
    }
}
