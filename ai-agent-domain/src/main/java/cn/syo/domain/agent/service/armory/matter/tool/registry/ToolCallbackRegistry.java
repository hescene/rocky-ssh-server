package cn.syo.domain.agent.service.armory.matter.tool.registry;

import cn.syo.domain.common.ApplicationContextVisitor;
import io.jsonwebtoken.lang.Collections;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import lombok.extern.slf4j.XSlf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * @author syo
 * @description 工具调用注册中心
 * @date 2026-11-06 19:41
 */
@Slf4j
@Component
public class ToolCallbackRegistry {

    @Resource
    private ApplicationContextVisitor applicationContextVisitor;

    // key为AgentAppId + AgentId + ToolName（相当于每个Agent的每个Provider有自己的一组调用工具）
    // 添加工具Id的原因是
    private final ConcurrentHashMap<String, List<ToolCallback>> groupTools = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, Map<String, ToolCallbackProvider>> groupProviders = new ConcurrentHashMap<>();

    public void setGroup(String groupKey, List<ToolCallback> callbacks) {
        groupTools.put(groupKey, callbacks);
    }

    /**
     * 添加Provider
     * @param agentKey agentKey
     * @param toolName toolName
     * @param provider provider
     */
    public void addProvider(String agentKey, String toolName, ToolCallbackProvider provider) {
        groupProviders.computeIfAbsent(agentKey, k -> new ConcurrentHashMap<>())  // 没有就建内层
                .put(toolName, provider);
        String groupKey = agentKey + "-" + toolName;
        groupTools.put(groupKey, resolveProvider(agentKey, toolName));
    }

    /**
     * 解析Provider的到工具调用列表
     * @param agentKey agentKey
     * @param providerName providerName
     * @return 调用工具列表
     */
    private List<ToolCallback> resolveProvider(String agentKey, String providerName) {
        Map<String, ToolCallbackProvider> groupProviderMap = groupProviders.get(agentKey);
        if (Collections.isEmpty(groupProviderMap)) {
            return new ArrayList<>();
        }

        ToolCallbackProvider toolCallbackProvider = groupProviderMap.get(providerName);
        if (Objects.equals(toolCallbackProvider, null)) {
            return new ArrayList<>();
        }


        return List.of(toolCallbackProvider.getToolCallbacks());
    }

    public void removeGroup(String agentKey, String toolName) {
        groupTools.remove(agentKey + "-" + toolName);
        groupProviders.remove(agentKey);
    }

    // 若组内某个Provider更新则对组内的Provider无效
    public void invalidateProvider(String agentKey, String toolName) {
        groupProviders.computeIfPresent(agentKey, (k, providers) -> {
            providers.remove(toolName);
            return providers.isEmpty() ? null : providers;   // 空了顺手把组删掉
        });
    }
}
