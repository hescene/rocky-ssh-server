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

    public record PendingCall(String callId, String clientId, String sessionId,
                              CompletableFuture<ToolResultMessage> future) {
    }

    private final ConcurrentMap<String, PendingCall> calls = new ConcurrentHashMap<>();

    public CompletableFuture<ToolResultMessage> register(String callId, String clientId, String sessionId) {
        CompletableFuture<ToolResultMessage> future = new CompletableFuture<>();
        calls.put(callId, new PendingCall(callId, clientId, sessionId, future));
        return future;
    }

    /** 客户端回传结果：找不到说明已超时/已取消，返回 false */
    public boolean complete(String callId, ToolResultMessage result) {
        PendingCall call = calls.remove(callId);
        if (call == null) {
            return false;
        }
        return call.future().complete(result);
    }

    /** 客户端断开：它名下所有待完成调用都失败 */
    public void failAllForClient(String clientId, String code) {
        for (PendingCall call : new ArrayList<>(calls.values())) {
            if (!clientId.equals(call.clientId())) {
                continue;
            }
            if (calls.remove(call.callId(), call)) {
                log.info("⚠️ 客户端断开，工具调用失败: callId={}, clientId={}, code={}",
                        call.callId(), clientId, code);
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
