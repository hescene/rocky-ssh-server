package cn.syo.trigger.ws.registry;

import cn.syo.types.ws.ctos.SessionMetaMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * @author syo
 * @description 保存client-socket-[session（指的是客户端的远程连接session）]的关系存储
 * @date 2026-10-27 22:54
 */
public class ClientSession {

    private Logger logger = LoggerFactory.getLogger("ClientSession");

    /**
     * 客户端Id
     */
    private final String clientId;
    /**
     * socketId（一个客户端Id和内部的socketId一一对应）
     */
    private volatile String socketId;
    /** 当前连接所用票据的签发顺序 */
    private volatile long ticketOrder;
    /**
     * clientId对应的远程连接会话信息，<sessionkey, sessions>
     */
    private volatile Map<String, SessionMetaMessage> sessions = Map.of();
    /**
     * 最后更新时间
     */
    private volatile long lastSeen = System.currentTimeMillis();

    public ClientSession(String clientId) {
        this.clientId = clientId;
    }

    /**
     * client新建socket连接
     * @param newSocketId 新socket连接
     * @param newOrder 新连接票据的签发顺序
     * @param newSessions 新远程连接信息列表
     * @return 旧连接socketId
     */
    synchronized String bind(String newSocketId, long newOrder, Map<String, SessionMetaMessage> newSessions) {
        // 防止同一个client同时发起hello导致并发修改错误
        String oldSocketId = this.socketId;
        this.socketId = newSocketId;
        this.ticketOrder = newOrder;
        this.sessions = newSessions;
        this.lastSeen = System.currentTimeMillis();
        return oldSocketId;
    }

    /**
     * 更新client界面上远程连接session信息
     * @param newSessions client对应界面上的远程连接
     */
    synchronized void updateSessions(Map<String, SessionMetaMessage> newSessions) {
        this.sessions = newSessions;
        this.lastSeen = System.currentTimeMillis();
    }

    /**
     * 只有当 fromSocketId 仍是当前连接时才更新会话列表。
     * @return true 已应用；false 来自过期连接，已丢弃
     */
    synchronized boolean updateSessionsIfCurrent(String fromSocketId, Map<String, SessionMetaMessage> newSessions) {
        if (!fromSocketId.equals(this.socketId)) {
            return false;
        }
        this.sessions = newSessions;
        this.lastSeen = System.currentTimeMillis();
        return true;
    }

    /**
     * 只有当 fromSocketId 仍是当前连接时才刷新心跳时间。
     */
    synchronized void touchIfCurrent(String fromSocketId) {
        if (!fromSocketId.equals(this.socketId)) {
            logger.info("🔔 旧连接的心跳，已忽略!");
            return;
        }
        this.lastSeen = System.currentTimeMillis();
    }

    /** 心跳判定：只读，不需要加锁 */
    public boolean isStale(long now, long idleTimeoutMs) {
        return now - lastSeen > idleTimeoutMs;
    }

    // 怕注解影响并发自己写getter方法
    public String clientId() { return clientId; }
    public String socketId() { return socketId; }
    long ticketOrder() { return ticketOrder; }
    public Map<String, SessionMetaMessage> sessions() { return sessions; }
    public long lastSeen() { return lastSeen; }
}
