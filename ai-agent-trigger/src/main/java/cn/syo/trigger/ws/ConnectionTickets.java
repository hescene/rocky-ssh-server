package cn.syo.trigger.ws;

import org.springframework.stereotype.Component;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class ConnectionTickets {
    public static final String CLIENT = "authenticatedClient";
    public static final String ORDER = "ticketOrder";
    /** order 为签发顺序，越大越新 */
    public record Ticket(String client, long order, long expires) {}
    private final Map<String, Ticket> tickets = new HashMap<>();
    private final Clock clock;
    private long lastOrder;

    public ConnectionTickets() { this(Clock.systemUTC()); }
    ConnectionTickets(Clock clock) { this.clock = clock; }

    public synchronized String issue(String client) {
        long now = clock.millis();
        tickets.values().removeIf(t -> t.expires() <= now || client.equals(t.client()));
        String code = UUID.randomUUID().toString();
        tickets.put(code, new Ticket(client, ++lastOrder, now + 30_000));
        return code;
    }

    public synchronized Ticket consume(String code) {
        Ticket ticket = tickets.remove(code);
        return ticket != null && ticket.expires() > clock.millis() ? ticket : null;
    }
}
