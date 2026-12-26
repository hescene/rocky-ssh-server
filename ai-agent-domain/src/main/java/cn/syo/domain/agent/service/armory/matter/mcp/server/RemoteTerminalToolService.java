package cn.syo.domain.agent.service.armory.matter.mcp.server;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import cn.syo.domain.agent.service.tool.PendingToolCallRegistry;
import cn.syo.domain.agent.service.tool.ToolCallFailure;
import cn.syo.domain.agent.service.tool.ToolCallSender;
import cn.syo.domain.agent.service.tool.ToolContextKeys;
import cn.syo.types.ws.ctos.ToolResultMessage;
import cn.syo.types.ws.stoc.ToolCallMessage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * @author syo
 * @description 通过 WebSocket 让桌面客户端在本轮请求绑定的 SSH 终端里执行命令。
 * 服务端只负责下发和等待，真正执行、危险命令审批都在客户端完成。
 */
@Slf4j
@Service
public class RemoteTerminalToolService {

    /** 回传给模型的最大字符数，避免把整屏输出塞进上下文 */
    private static final int MAX_RESULT_CHARS = 20_000;

    /** 允许模型指定的最大超时（秒） */
    private static final int MAX_TIMEOUT_SECONDS = 600;

    @Resource
    private PendingToolCallRegistry pendingToolCallRegistry;

    @Resource
    private ToolCallSender toolCallSender;

    @Resource
    private WebSocketProperties webSocketProperties;

    public record CommandResult(boolean ok, String output, Integer exitCode, String error, long durationMs) {
        static CommandResult fail(String code) {
            return new CommandResult(false, "", null, code, 0);
        }
    }

    @Tool(name = "run_command",
            description = "在用户发起本轮对话时选定的 SSH 终端里执行一条命令，返回退出码和合并后的输出（stdout+stderr）。"
                    + "命令会真实作用在远端主机上，危险命令会由客户端弹框让用户确认；用户拒绝时 ok=false、error=rejected_by_user。"
                    + "不要执行交互式命令（vim/top/less 等），需要分页用 head/tail，需要确认时加 -y/--yes。")
    public CommandResult runCommand(
            @ToolParam(description = "要执行的单行命令") String command,
            @ToolParam(required = false, description = "超时秒数，可省略") Integer timeoutSeconds,
            @ToolParam(required = false, description = "执行这条命令的原因，会展示给用户") String reason,
            ToolContext toolContext) {

        String clientId = contextValue(toolContext, ToolContextKeys.CLIENT_ID);
        String sessionId = contextValue(toolContext, ToolContextKeys.SESSION_ID);
        if (clientId == null) {
            log.warn("⚠️ run_command 缺少 clientId，无法下发到客户端");
            return CommandResult.fail("client_offline");
        }

        String sessionKey = contextValue(toolContext, ToolContextKeys.SESSION_KEY);
        String turnId = contextValue(toolContext, ToolContextKeys.TURN_ID);
        if (sessionKey == null || turnId == null) {
            return CommandResult.fail("session_unavailable");
        }
        String trimmed = command == null ? "" : command.trim();
        if (trimmed.isEmpty()) {
            return CommandResult.fail("invalid_command");
        }

        int timeout = timeoutOf(timeoutSeconds);
        String callId = UUID.randomUUID().toString();
        CompletableFuture<ToolResultMessage> future =
                pendingToolCallRegistry.register(callId, clientId, sessionId);

        boolean sent = toolCallSender.sendToolCall(clientId,
                new ToolCallMessage(callId, turnId, sessionKey, trimmed, timeout * 1000, reason));
        if (!sent) {
            pendingToolCallRegistry.remove(callId);
            return CommandResult.fail("client_offline");
        }

        log.info("🧰 下发工具调用: callId={}, clientId={}, sessionId={}",
                callId, clientId, sessionId);

        try {
            ToolResultMessage result = future.get(timeout, TimeUnit.SECONDS);
            String output = result.output() == null ? "" : result.output();
            if (output.length() > MAX_RESULT_CHARS) {
                output = output.substring(0, MAX_RESULT_CHARS) + "\n...[输出已截断]";
            }
            return new CommandResult(result.ok(), output, result.exitCode(), result.error(), result.durationMs());
        } catch (TimeoutException e) {
            pendingToolCallRegistry.remove(callId);
            toolCallSender.sendCancel(clientId, callId);
            log.warn("⏱ 工具调用超时: callId={}, timeout={}s", callId, timeout);
            return CommandResult.fail("timeout");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ToolCallFailure failure) {
                return CommandResult.fail(failure.code());
            }
            log.error("❌ 工具调用失败: callId={}", callId, e);
            return CommandResult.fail("internal_error");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            pendingToolCallRegistry.remove(callId);
            toolCallSender.sendCancel(clientId, callId);
            return CommandResult.fail("cancelled");
        }
    }

    private int timeoutOf(Integer timeoutSeconds) {
        int fallback = webSocketProperties.getCallTimeoutSeconds();
        if (timeoutSeconds == null) {
            return Math.max(1, fallback);
        }
        return Math.min(MAX_TIMEOUT_SECONDS, Math.max(1, timeoutSeconds));
    }

    // ToolContext将会设置sessionKey
    private static String contextValue(ToolContext toolContext, String key) {
        if (toolContext == null) {
            return null;
        }
        Object value = toolContext.getContext().get(key);
        if (value instanceof String text && !text.isBlank()) {
            return text;
        }
        return null;
    }
}
