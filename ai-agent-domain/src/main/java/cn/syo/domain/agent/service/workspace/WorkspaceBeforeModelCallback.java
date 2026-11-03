package cn.syo.domain.agent.service.workspace;

import cn.syo.domain.agent.service.tool.ToolContextKeys;
import com.google.adk.agents.CallbackContext;
import com.google.adk.agents.Callbacks;
import com.google.adk.models.LlmRequest;
import com.google.adk.models.LlmResponse;
import com.google.genai.types.GenerateContentConfig;
import io.reactivex.rxjava3.core.Maybe;

import java.util.HashMap;
import java.util.Map;

/**
 * @author syo
 * @description 模型调用前把当前会话的工作目录写入 LlmRequest.config.labels，供 MySpringAI 注入 ToolContext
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
}
