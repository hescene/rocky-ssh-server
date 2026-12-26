package cn.syo.trigger.job;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import cn.syo.trigger.ws.registry.ClientRegistry;
import cn.syo.trigger.ws.registry.ClientSession;
import cn.syo.types.ws.stoc.PingMessage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * @author syo
 * @description WebSocket相关的定时任务
 * @date 2026-10-29 02:20
 */
@Slf4j
@Component
public class AgentWsHeartBeatJob {

    @Resource
    private ClientRegistry clientRegistry;

    @Resource
    private WebSocketProperties webSocketProperties;

    /**
     * fixedDelay：上一次执行完再等 interval 再执行。
     * 用 fixedRate 的话，如果某次 tick 因为发送阻塞耗时 10s，
     * 后续 tick 会立刻补跑，越积越多。
     */
    @Scheduled(fixedDelayString = "${ai.agent.ws.heartbeat-seconds:25}",
            timeUnit = TimeUnit.SECONDS)
    public void heartBeat() {
        long now = System.currentTimeMillis();
        long idleTimeoutMs = webSocketProperties.getIdleTimeoutSeconds() * 1000L;

        Map<String, ClientSession> allRegisteredClients = clientRegistry.all();

        if (allRegisteredClients.isEmpty()) {
            return ;
        }

        log.info("🔔 心跳 tick: clients={}", allRegisteredClients.size());
        allRegisteredClients.forEach((clientId, client) -> {
            String socketId = client.socketId();
            long lastSeen = client.lastSeen();
            if (client.isStale(now, idleTimeoutMs)) {
                if (clientRegistry.closeIfStale(clientId, socketId, idleTimeoutMs)) {
                    log.warn("⚠️ 心跳超时，关闭连接: clientId={}, socketId={}, lastSeen={}s 前",
                            clientId, socketId, (now - lastSeen) / 1000);
                }
                return ;
            }

            if (!clientRegistry.send(clientId, new PingMessage(now))) {
                // 连接对象不可用（已关闭但回调还没跑），下一轮 tick 会按超时清掉
                log.warn("⚠️ ping 发送失败: clientId={}", clientId);
            }
        });
    }

    @Scheduled(fixedDelayString = "${ai.agent.ws.clear-no-hello-client-interval-seconds:60}",
            timeUnit = TimeUnit.SECONDS)
    public void cleanNoHelloClient() {
        clientRegistry.sweepUnregistered();
    }
}