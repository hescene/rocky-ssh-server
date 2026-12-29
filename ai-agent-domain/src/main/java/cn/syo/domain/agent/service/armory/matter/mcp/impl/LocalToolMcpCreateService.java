package cn.syo.domain.agent.service.armory.matter.mcp.impl;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.service.armory.matter.mcp.IToolMcpCreateService;
import io.jsonwebtoken.lang.Collections;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * @author syo
 * @description 本地 mcp工具服务
 * @date 2026-10-21 15:33
 */
@Slf4j
@Service
public class LocalToolMcpCreateService implements IToolMcpCreateService {

    @Resource
    ApplicationContext applicationContext;

    @Override
    public List<ToolCallback> buildToolCallbacks(AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp) {
        List<AiAgentConfigTableVO.AgentModule.ToolMcp.LocalServerParameters> localConfigs = toolMcp.getLocal();
        ArrayList<ToolCallback> toolCallbackArrayList = new ArrayList<>();

        if (Collections.isEmpty(localConfigs)) {
            return java.util.Collections.emptyList();
        }

        for (var localConfig : localConfigs) {
            if (localConfig != null) {
                String providerName = localConfig.getName();
                try {
                    log.info("\uD83D\uDE80 {} tool sse mcp 开始初始化", providerName);
                    ToolCallbackProvider localToolCallbackProvider = (ToolCallbackProvider) applicationContext.getBean(providerName);
                    ToolCallback[] toolCallbacks = localToolCallbackProvider.getToolCallbacks();
                    toolCallbackArrayList.addAll(List.of(toolCallbacks));
                    log.info("✅ tool local mcp initialize {}", providerName);
                } catch (Exception e) {
                    log.info("❌ {} tool local mcp init fail: {}", providerName, McpInitFailure.reason(e));
                }
            } else {
                log.info("⚠️ exist tool local mcp is null");
            }
        }

        return toolCallbackArrayList;
    }
}
