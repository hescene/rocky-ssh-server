package cn.syo.domain.agent.service.armory.matter.plugin;

import com.google.adk.agents.BaseAgent;
import com.google.adk.agents.CallbackContext;
import com.google.adk.agents.InvocationContext;
import com.google.adk.models.LlmRequest;
import com.google.adk.models.LlmResponse;
import com.google.adk.plugins.BasePlugin;
import com.google.genai.types.Content;
import io.reactivex.rxjava3.core.Maybe;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.Optional;

/**
 * @author syo
 * @description Agent运行插件
 * @date 2026-10-22 01:28
 */
@Slf4j
@Service("AgentRunningTracePlugin")
public class AgentRunningTracePlugin extends BasePlugin {

    public AgentRunningTracePlugin(String name) {
        super(name);
    }

    public AgentRunningTracePlugin() {
        super("AgentRunningTracePlugin");
    }

    @Override
    public Maybe<Content> onUserMessageCallback(InvocationContext invocationContext, Content userMessage) {
        log.info("用户消息: {}", userMessage.text());
        return super.onUserMessageCallback(invocationContext, userMessage);
    }

    @Override
    public Maybe<Content> beforeAgentCallback(BaseAgent agent, CallbackContext callbackContext) {
        String agentName = agent.name();
        String description = agent.description();
        log.info("智能体名称:{}", agentName);
        log.info("智能体描述:{}", description);
        return super.beforeAgentCallback(agent, callbackContext);
    }

    @Override
    public Maybe<LlmResponse> beforeModelCallback(CallbackContext callbackContext, LlmRequest.Builder llmRequestBuilder) {
        Optional<String> model = llmRequestBuilder.build().model();
        log.info("AI 模型:{}", model.orElse(""));
        return super.beforeModelCallback(callbackContext, llmRequestBuilder);
    }
}
