package cn.syo.domain.agent.service.workspace;

import cn.syo.domain.agent.service.tool.ToolContextKeys;
import com.google.adk.agents.CallbackContext;
import com.google.adk.agents.Callbacks;
import com.google.adk.events.Event;
import com.google.adk.models.LlmRequest;
import com.google.adk.models.LlmResponse;
import com.google.genai.types.GenerateContentConfig;
import io.reactivex.rxjava3.core.Maybe;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author syo
 * @description 将会话工作目录和本轮 SSH 终端写入 LlmRequest.config.labels，供 MySpringAI 注入 ToolContext
 */
public class WorkspaceBeforeModelCallback implements Callbacks.BeforeModelCallback {

    private final WorkspaceRegistry workspaceRegistry;

    public WorkspaceBeforeModelCallback(WorkspaceRegistry workspaceRegistry) {
        this.workspaceRegistry = workspaceRegistry;
    }

    @Override
    public Maybe<LlmResponse> call(CallbackContext callbackContext, LlmRequest.Builder llmRequestBuilder) {
        String workDir = workspaceRegistry.getOrDefault(callbackContext.sessionId()).toString();

        GenerateContentConfig config = llmRequestBuilder.build()
                .config()
                .orElseGet(() -> GenerateContentConfig.builder().build());

        Map<String, String> labels = new HashMap<>(config.labels().orElse(Map.of()));
        labels.put(WorkspaceRegistry.LABEL_KEY, workDir);
        labels.remove(ToolContextKeys.LABEL_SESSION_KEY);
        // 同一聊天可跨标签页甚至有并发请求，只接受当前 invocation 的用户事件。
        terminalForTurn(callbackContext.events(), callbackContext.invocationId())
                .ifPresent(target -> labels.put(ToolContextKeys.LABEL_SESSION_KEY, target));

        labels.remove(ToolContextKeys.TURN_ID);
        valueForTurn(callbackContext.events(), callbackContext.invocationId(), ToolContextKeys.TURN_ID)
                .ifPresent(id -> labels.put(ToolContextKeys.TURN_ID, id));

        // 仅读取当前 invocation 用户事件中的显式模型 ID，避免跨会话/并发轮次串模型
        labels.remove(ToolContextKeys.LABEL_MODEL_ID);
        valueForTurn(callbackContext.events(), callbackContext.invocationId(), ToolContextKeys.MODEL_ID)
                .ifPresent(modelId -> labels.put(ToolContextKeys.LABEL_MODEL_ID, modelId));

        // userId 就是 clientId（ChatService 用 clientId 作为 ADK userId），透传给工具层
        if (callbackContext.userId() != null) {
            labels.put(ToolContextKeys.LABEL_CLIENT_ID, callbackContext.userId());
        }
        if (callbackContext.sessionId() != null) {
            labels.put(ToolContextKeys.LABEL_SESSION_ID, callbackContext.sessionId());
        }
        llmRequestBuilder.config(config.toBuilder().labels(labels).build());

        return Maybe.empty();
    }

    static Optional<String> terminalForTurn(List<Event> events, String invocationId) {
        return valueForTurn(events, invocationId, ToolContextKeys.LABEL_SESSION_KEY);
    }

    private static Optional<String> valueForTurn(List<Event> events, String invocationId, String field) {
        for (int i = events.size() - 1; i >= 0; i--) {
            Event event = events.get(i);
            if ("user".equals(event.author()) && event.invocationId().equals(invocationId)) {
                Object value = event.actions().stateDelta().get(field);
                return value instanceof String key && !key.isBlank() ? Optional.of(key) : Optional.empty();
            }
        }
        return Optional.empty();
    }
}
