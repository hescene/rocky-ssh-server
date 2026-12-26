package cn.syo.domain.agent.service.tool;

import cn.syo.types.ws.ctos.ToolResultMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * @author syo
 * @description 等待客户端回传结果的工具调用注册表
 */
@Slf4j
@Component
public class PendingToolCallRegistry {

    public record PendingCall(String callId, String clientId, String sessionId, String socketId,
                              CompletableFuture<ToolResultMessage> future) {
    }

    private final ConcurrentMap<String, PendingCall> calls = new ConcurrentHashMap<>();

    public CompletableFuture<ToolResultMessage> register(String callId, String clientId, String sessionId) {
        CompletableFuture<ToolResultMessage> future = new CompletableFuture<>();
        calls.put(callId, new PendingCall(callId, clientId, sessionId, null, future));
        return future;
    }

    /** 在连接注册表的发送锁内固定本次调用的接收连接。 */
    public boolean bindSocket(String callId, String clientId, String socketId) {
        PendingCall call = calls.get(callId);
        return call != null && call.socketId() == null && call.clientId().equals(clientId)
                && calls.replace(callId, call, new PendingCall(callId, clientId, call.sessionId(), socketId, call.future()));
    }

    public boolean complete(String clientId, String socketId, ToolResultMessage result) {
        PendingCall call = calls.get(result.callId());
        return call != null && call.clientId().equals(clientId) && socketId.equals(call.socketId())
                && calls.remove(result.callId(), call) && call.future().complete(result);
    }

    /** 客户端断开：它名下所有待完成调用都失败 */
    public void failAllForSocket(String socketId, String code) {
        for (PendingCall call : new ArrayList<>(calls.values())) {
            if (!socketId.equals(call.socketId())) {
                continue;
            }
            if (calls.remove(call.callId(), call)) {
                log.info("⚠️ 客户端断开，工具调用失败: callId={}, clientId={}, code={}",
                        call.callId(), call.clientId(), code);
                call.future().completeExceptionally(new ToolCallFailure(code));
            }
        }
    }

    /** 一轮对话被取消（用户点停止）：返回被取消的调用，方便调用方向客户端发 cancel */
    public List<PendingCall> cancelBySession(String sessionId) {
        List<PendingCall> cancelled = new ArrayList<>();
        for (PendingCall call : new ArrayList<>(calls.values())) {
            if (!sessionId.equals(call.sessionId())) {
                continue;
            }
            if (calls.remove(call.callId(), call)) {
                call.future().completeExceptionally(new ToolCallFailure("cancelled"));
                cancelled.add(call);
            }
        }
        return cancelled;
    }

    /** 工具正常结束时兜底清理 */
    public void remove(String callId) {
        calls.remove(callId);
    }
}
