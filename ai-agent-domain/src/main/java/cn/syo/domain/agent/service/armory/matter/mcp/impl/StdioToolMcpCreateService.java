package cn.syo.domain.agent.service.armory.matter.mcp.impl;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.service.armory.matter.mcp.IToolMcpCreateService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.lang.Collections;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * @author syo
 * @description Stdio Mcp工具服务
 * @date 2026-10-21 15:25
 */
@Slf4j
@Service
public class StdioToolMcpCreateService implements IToolMcpCreateService {
    @Override
    public List<ToolCallback> buildToolCallbacks(AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp) {

        List<AiAgentConfigTableVO.AgentModule.ToolMcp.StdioServerParameters> stdioConfigs = toolMcp.getStdio();
        List<McpSyncClient> mcpSyncClients = new ArrayList<>();

        // 未配置返回空列表
        if (Collections.isEmpty(stdioConfigs)) {
            return java.util.Collections.emptyList();
        }

        for (var stdioConfig : stdioConfigs) {
            if (null != stdioConfig) {
                try {
                    log.info("\uD83D\uDE80 {} tool stdio mcp 开始初始化", stdioConfig.getName());
                    AiAgentConfigTableVO.AgentModule.ToolMcp.StdioServerParameters.ServerParameters serverParameters = stdioConfig.getServerParameters();

                    ServerParameters stdioParams = ServerParameters.builder(serverParameters.getCommand())
                            .args(serverParameters.getArgs())
                            .env(serverParameters.getEnv())
                            .build();

                    McpSyncClient mcpSyncClient = McpClient.sync(new StdioClientTransport(stdioParams, new JacksonMcpJsonMapper(new ObjectMapper())))
                            .requestTimeout(Duration.ofSeconds(stdioConfig.getRequestTimeout())).build();
                    McpSchema.InitializeResult initialize = mcpSyncClient.initialize();

                    mcpSyncClients.add(mcpSyncClient);
                    log.info("✅ {} tool stdio mcp init {}...", stdioConfig.getName(), initialize);

                } catch (Exception e) {
                    log.info("❌ {} tool stdio mcp init fail: {}", stdioConfig.getName(), e.getCause().toString());
                }
            } else {
                log.info("⚠️ exist tool stdio mcp is null...");
            }
        }

        return List.of(SyncMcpToolCallbackProvider.builder()
                .mcpClients(mcpSyncClients).build()
                .getToolCallbacks());
    }
}