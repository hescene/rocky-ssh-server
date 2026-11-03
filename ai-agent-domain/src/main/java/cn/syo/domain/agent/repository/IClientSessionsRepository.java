package cn.syo.domain.agent.repository;

import com.google.adk.sessions.Session;
import java.util.List;

/**
 * @author syo
 * @description 客户端Session仓储
 * @date 2026-10-31 21:42
 */
public interface IClientSessionsRepository {
    /**
     * 为app中对应的客户端生成一个session（一个客户端可以有多个session，最多不能超过3个）
     * @param appId appId（这个appId很重要，Runner创建时需要一致）
     * @param clientId clientId
     * @return 新建的SessionId
     */
    String generateSession(String appId, String clientId);

    /**
     * 获取客户端会话列表
     * @param clientId clientId
     * @return clientId所拥有的会话列表
     */
    List<String> getClientSessions(String clientId);

    /**
     * 获取客户端会话列表
     * @param clientId clientId
     * @return clientId所拥有的会话列表
     */
    List<Session> getClientSessionsInfo(String clientId);

    /**
     * 获取客户端会话
     * @param clientId clientId
     * @return clientId中sessionId的Session对象
     */
    Session getClientSession(String clientId, String sessionId);

    /**
     * 移除客户端Session
     * @param clientId clientId
     * @param sessionId sessionId
     * @return 结果
     */
    boolean removeClientSession(String clientId, String sessionId);
}
