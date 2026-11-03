package cn.syo.infrastructure.memory;

import cn.syo.domain.agent.repository.IClientSessionsRepository;
import com.google.adk.sessions.BaseSessionService;
import com.google.adk.sessions.Session;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author syo
 * @description 客户端会话仓储服务
 * @date 2026-11-04 01:23
 */
@Slf4j
@Repository
public class MemoryClientSessionsRepository implements IClientSessionsRepository {

    @Resource
    private BaseSessionService agentSessionService; // 统一使用一个agentSessionService创建

    // 保存ClientId, SessionId, Session
    private final Map<String, Map<String, Session>> sessions = new ConcurrentHashMap<>();

    @Override
    public String generateSession(String appId, String clientId) {
        Session session = agentSessionService.createSession(appId, clientId).blockingGet();
        synchronized (sessions) {
            sessions.putIfAbsent(clientId, new ConcurrentHashMap<>());
            sessions.get(clientId).putIfAbsent(session.id(), session);
        }
        return session.id();
    }

    @Override
    public List<String> getClientSessions(String clientId) {
        Map<String, Session> sessionMap = sessions.get(clientId);

        if (sessionMap == null) {
            return Collections.emptyList();
        }

        return sessions.get(clientId).keySet().stream().toList();
    }

    @Override
    public List<Session> getClientSessionsInfo(String clientId) {
        Map<String, Session> sessionMap = sessions.get(clientId);

        if (sessionMap == null) {
            return Collections.emptyList();
        }

        return sessions.get(clientId).values().stream().toList();
    }

    @Override
    public Session getClientSession(String clientId, String sessionId) {
        Map<String, Session> sessionMap = sessions.get(clientId);
        if (sessionMap == null) {
            return null;
        }

        return sessionMap.getOrDefault(sessionId, null);
    }

    @Override
    public boolean removeClientSession(String clientId, String sessionId) {
        synchronized (clientId.intern()) {
            Map<String, Session> clientSessions = sessions.get(clientId);
            if (clientSessions != null) {
                clientSessions.remove(sessionId);
                return true;
            }
            return false;
        }
    }
}
