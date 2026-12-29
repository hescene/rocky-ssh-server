package cn.syo.domain.agent.service.armory.context;

import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.HashMap;
import java.util.Map;

/**
 * @author syo
 * @description 动态上下文用于存储装配过程的上下文
 * @date 2026-10-17 20:28
 */
@Data
@NoArgsConstructor
public class DynamicContext {
    public static final String CONTEXT_KEY_OPEN_AI_API = "context_key_open_ai_api";
    public static final String CONTEXT_KEY_CHAT_MODELS = "context_key_chat_models";
    public static final String CONTEXT_KEY_AGENTS = "context_key_agents";
    public static final String CONTEXT_KEY_AGENT_WORKFLOW_META_INFO_TABLE = "context_key_agent_meta_info_table";
    public static final String CONTEXT_KEY_AGENT_WORKFLOW_INIT_SEQ = "context_key_agent_workflow_init_seq";
    public static final String CONTEXT_KEY_AGENT_WORKFLOW_INIT_CURRENT = "context_key_agent_workflow_init_current";
    private boolean firstVisitAgentWorkflowArmoryNode = true;
    /** 本次装配的结束节点，走完该节点即停止 */
    private Class<?> endArmoryClass;

    private final Map<String, Object> context = new HashMap<>();

    public <T> void setVal(String key, T value) {
        context.put(key, value);
    }

    public <T> T getVal(String key) {
        return (T)context.get(key);
    }
}