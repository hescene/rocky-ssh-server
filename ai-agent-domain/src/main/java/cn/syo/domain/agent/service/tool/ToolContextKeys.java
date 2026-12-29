package cn.syo.domain.agent.service.tool;

/**
 * @author syo
 * @description 工具调用上下文在 LlmRequest.labels 与 Spring AI ToolContext 之间传递用的 key
 */
public final class ToolContextKeys {

    /** LlmRequest.config.labels 中的客户端 id（ADK userId 就是 clientId） */
    public static final String LABEL_CLIENT_ID = "ai.agent.clientId";

    /** LlmRequest.config.labels 中的 ADK 会话 id */
    public static final String LABEL_SESSION_ID = "ai.agent.sessionId";

    /** Spring AI ToolContext 中的客户端 id */
    public static final String CLIENT_ID = "clientId";

    /** Spring AI ToolContext 中的 ADK 会话 id */
    public static final String SESSION_ID = "sessionId";

    public static final String SESSION_KEY = "sessionKey";
    public static final String LABEL_SESSION_KEY = "ai.agent.sessionKey";

    public static final String TURN_ID = "ai.agent.turnId";

    /** 本轮显式选择的模型 ID，由用户事件 stateDelta 透传给单 Runner 的当前轮次 */
    public static final String MODEL_ID = "ai.agent.modelId";
    public static final String LABEL_MODEL_ID = "ai.agent.modelId";

    private ToolContextKeys() {
    }
}
