package cn.syo.trigger.ws.registry;

import cn.syo.trigger.ws.WsSender;
import cn.syo.types.ws.WsMessage;
import cn.syo.types.ws.ctos.SessionMetaMessage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * @author syo
 * @description 客户端注册中心，实现连接的bind和unbind，以及界面会话反查socketId等
 * @date 2026-10-27 23:11
 */
@Slf4j
@Component
public class ClientRegistry {

    /** 单次发送最多阻塞 10s，发送缓冲上限 512KB */
    private static final int SEND_TIME_LIMIT_MS = 10_000;
    private static final int SEND_BUFFER_LIMIT = 512 * 1024;
    /** 从 WebSocket 建立开始，至少给客户端 10 秒发送 hello，超时后由下一轮扫描清理。 */
    private static final long HELLO_GRACE_NANOS = TimeUnit.SECONDS.toNanos(10);

    private final LongSupplier nanoTime;

    public ClientRegistry() {
        this(System::nanoTime);
    }

    ClientRegistry(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    /** 注册状态与连接同生共灭，重连时不继承上一条连接的状态。 */
    private static final class TrackedSession extends ConcurrentWebSocketSessionDecorator {
        final long attachedNanos;
        volatile boolean registered;

        TrackedSession(WebSocketSession raw, long attachedNanos) {
            super(raw, SEND_TIME_LIMIT_MS, SEND_BUFFER_LIMIT);
            this.attachedNanos = attachedNanos;
        }
    }

    @Resource
    private WsSender wsSender;

    @Resource
    private cn.syo.domain.agent.service.tool.PendingToolCallRegistry pending;

    // 保存socketId -> Socket会话对象
    private final ConcurrentHashMap<String, TrackedSession> socketToWebSocketSession = new ConcurrentHashMap<>();

    // 保存clientId -> ClientSession
    private final ConcurrentHashMap<String, ClientSession> clientToClientSession = new ConcurrentHashMap<>();

    /** 连接建立时调用：包一层并发安全的 session 并登记 */
    public void attach(WebSocketSession rawSession) {
        socketToWebSocketSession.put(rawSession.getId(), new TrackedSession(rawSession, nanoTime.getAsLong()));
    }

    /** @return true 已绑定；false 连接已失效，或其票据早于当前已绑定的连接 */
    public boolean bind(String clientId, WebSocketSession rawSession, long ticketOrder, List<SessionMetaMessage> sessions) {
        // 1. 第一步根据原始socket session获取被包装等并发安全的socket session（一定得拿到否则就是前面建立连接的时候没有调用attach方法）
        TrackedSession webSocketSession = socketToWebSocketSession.get(rawSession.getId());
        if (webSocketSession == null || !webSocketSession.isOpen()) {
            log.warn("⚠️ bind 失败：连接未登记, socketId={}", rawSession.getId());
            return false;
        }

        // 2. 先锁要新建立的连接
        synchronized (webSocketSession.getId().intern()) {
            // 客户端数据重新绑定
            synchronized (clientId.intern()) {
                // 等锁期间连接可能已被关闭或清理
                if (socketToWebSocketSession.get(webSocketSession.getId()) != webSocketSession) return false;

                // 旧票据的 hello 迟到：保留已绑定的新连接，只关闭迟到的这条
                ClientSession current = clientToClientSession.get(clientId);
                if (current != null && ticketOrder < current.ticketOrder()) {
                    socketToWebSocketSession.remove(webSocketSession.getId(), webSocketSession);
                    closeQuietly(webSocketSession);
                    log.info("🔔 忽略旧票据的迟到 hello: clientId={}, socketId={}", clientId, webSocketSession.getId());
                    return false;
                }

                // 绑定新连接
                ClientSession clientSession = clientToClientSession.computeIfAbsent(clientId, ClientSession::new);
                HashMap<String, SessionMetaMessage> newSessions = new HashMap<>();
                sessions.forEach(x -> newSessions.put(x.sessionKey(), x));
                String previousSocketId = clientSession.bind(webSocketSession.getId(), ticketOrder, newSessions);
                webSocketSession.registered = true;

                // 如果旧连接数据不为空则清除旧连接数据
                if (previousSocketId != null && !previousSocketId.equals(webSocketSession.getId())) {
                    WebSocketSession previous = socketToWebSocketSession.remove(previousSocketId);

                    pending.failAllForSocket(previousSocketId, "client_offline");
                    closeQuietly(previous);
                    log.info("🔔 同一 clientId 重连，已关闭旧连接: clientId={}, old={}, new={}",
                            clientId, previousSocketId, webSocketSession.getId());
                }
                return true;
            }
        }
    }

    private ClientSession clientOf(WebSocketSession rawSession) {
        Optional<ClientSession> first = clientToClientSession.values().stream()
                .filter(x -> x.socketId().equals(rawSession.getId())).findFirst();
        return first.orElse(null);
    }

    /** 连接关闭时用：根据 socketId 反查 clientId（detach 之后映射就没了，必须先查） */
    public Optional<String> clientIdOfSocket(String socketId) {
        return clientToClientSession.values().stream()
                .filter(x -> socketId.equals(x.socketId()))
                .map(ClientSession::clientId)
                .findFirst();
    }

    public boolean updateSessions(WebSocketSession rawSession, List<SessionMetaMessage> sessions) {
        ClientSession client = clientOf(rawSession);
        if (client == null) {
            log.warn("⚠️ session_update 来自未绑定的连接, socketId={}", rawSession.getId());
            return false;
        }

        HashMap<String, SessionMetaMessage> newSessions = new HashMap<>();
        sessions.forEach(x -> newSessions.put(x.sessionKey(), x));

        // 更新线程安全
        return client.updateSessionsIfCurrent(rawSession.getId(), newSessions);
    }

    /** 连接关闭时调用 */
    public void detach(String socketId) {
        // 这个连接确定关闭了，先锁对应socketId
        synchronized (socketId.intern()) {
            WebSocketSession webSocketSession = socketToWebSocketSession.remove(socketId);
            if (webSocketSession == null) {
                return ;
            }

            // 获取对应的session并去除
            ClientSession clientSession = clientOf(webSocketSession);
            if (clientSession == null) {
                return ;
            }

            // 加锁并判断当前客户端已经确定没连接了防止删除新建的连接
            synchronized (clientSession.clientId().intern()) {
                if (clientSession.socketId().equals(socketId)) {
                    clientToClientSession.remove(clientSession.clientId());
                }
            }
        }
    }

    public void touch(WebSocketSession rawSession) {
        ClientSession client = clientOf(rawSession);
        if (client != null) client.touchIfCurrent(client.socketId());
    }

    /** 主动给某个客户端发消息 */
    public boolean send(String clientId, WsMessage message) {
        // 发消息确保clientId的信息不改变
        synchronized (clientId.intern()) {
            ClientSession client = clientToClientSession.get(clientId);
            if (client == null || client.socketId() == null) return false;
            WebSocketSession session = socketToWebSocketSession.get(client.socketId());
            if (session == null || !session.isOpen()) return false;
            if (message instanceof cn.syo.types.ws.stoc.ToolCallMessage call
                    && !pending.bindSocket(call.callId(), clientId, session.getId())) return false;
            wsSender.send(session, message);
            return true;
        }
    }

    // 只读不保证实时性
    public WebSocketSession getSessionFromSessionKey(String sessionKey) {
        Collection<ClientSession> values = clientToClientSession.values();
        Optional<ClientSession> first = values.stream().filter(x -> x.sessions().containsKey(sessionKey)).findFirst();
        return first.map(clientSession -> socketToWebSocketSession.get(clientSession.socketId())).orElse(null);
    }

    public void sweepUnregistered() {
        long now = nanoTime.getAsLong();
        int closed = 0;
        for (var entry : socketToWebSocketSession.entrySet()) {
            TrackedSession session = entry.getValue();
            if (session.registered || now - session.attachedNanos < HELLO_GRACE_NANOS) continue;

            String socketId = entry.getKey();
            synchronized (socketId.intern()) {
                // 与 bind 串行，等锁时可能已完成 hello、断开或被另一轮清理摘除。
                if (session.registered || !socketToWebSocketSession.remove(socketId, session)) continue;
            }
            closeQuietly(session);
            closed++;
            log.info("♻️ 清理残留连接: socketId={}", socketId);
        }
        log.info("♻️ 当前轮清理残留连接个数: {}", closed);
    }

    public void closeQuietly(WebSocketSession session) {
        if (session == null) return;
        try {
            session.close(CloseStatus.NORMAL);
        } catch (Exception e) {
            log.debug("❌ 关闭旧连接失败: {}", e.getMessage());
        }
    }

    public Map<String, ClientSession> all() {
        return clientToClientSession;
    }

    /**
     * 心跳超时关闭：锁内复核仍是当初判定的连接且仍然超时，避免误关刚重连或刚恢复的连接。
     * 加锁顺序与 bind/detach 一致：先 socket 后 client。
     */
    public boolean closeIfStale(String clientId, String socketId, long idleTimeoutMs) {
        if (socketId == null) return false;
        WebSocketSession stale;
        synchronized (socketId.intern()) {
            synchronized (clientId.intern()) {
                ClientSession client = clientToClientSession.get(clientId);
                if (client == null || !socketId.equals(client.socketId())
                        || !client.isStale(System.currentTimeMillis(), idleTimeoutMs)) {
                    return false;
                }
                clientToClientSession.remove(clientId, client);
                stale = socketToWebSocketSession.remove(socketId);
            }
        }
        pending.failAllForSocket(socketId, "client_offline");
        closeQuietly(stale);
        return true;
    }
}
