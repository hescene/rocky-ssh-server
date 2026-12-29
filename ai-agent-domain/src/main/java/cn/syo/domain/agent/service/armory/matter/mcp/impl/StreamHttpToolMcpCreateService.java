package cn.syo.domain.agent.service.armory.matter.mcp.impl;


import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.service.armory.matter.mcp.IToolMcpCreateService;
import io.jsonwebtoken.lang.Collections;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * @author syo
 * @description Stream Http Mcp工具服务
 * @date 2026-10-21 15:29
 */
@Slf4j
@Service
public class StreamHttpToolMcpCreateService implements IToolMcpCreateService {
    @Override
    public List<ToolCallback> buildToolCallbacks(AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp) {

        List<AiAgentConfigTableVO.AgentModule.ToolMcp.StreamHttpSeverParameters> streamHttpConfigs = toolMcp.getStreamHttp();
        List<McpSyncClient> mcpSyncClients = new ArrayList<>();

        // 如果未配置则返回空列表
        if (Collections.isEmpty(streamHttpConfigs)) {
            return java.util.Collections.emptyList();
        }

        for (var streamHttpConfig : streamHttpConfigs) {
            if (streamHttpConfig != null) {
                try {
                    log.info("\uD83D\uDE80 {} tool stream http mcp 开始初始化", streamHttpConfig.getName());
                    McpSyncHttpClientRequestCustomizer auth =
                            (builder, method, endpoint, body, context) ->
                                    builder.header(
                                            "Authorization",
                                            "Bearer " + streamHttpConfig.getApiKey()
                                    );

                    HttpClientStreamableHttpTransport transport =
                            HttpClientStreamableHttpTransport
                                    .builder(streamHttpConfig.getUri())
                                    .endpoint(streamHttpConfig.getHttpEndpoint())
                                    .httpRequestCustomizer(auth)
                                    .connectTimeout(Duration.ofSeconds(streamHttpConfig.getConnectTimeout()))
                                    .build();

                    McpSyncClient client = McpClient.sync(transport)
                            .requestTimeout(Duration.ofSeconds(streamHttpConfig.getRequestTimeout()))
                            .initializationTimeout(Duration.ofSeconds(streamHttpConfig.getRequestTimeout()))
                            .build();

                    var initResult = client.initialize();

                    mcpSyncClients.add(client);
                    log.info("✅ {} http stream mcp init {}...", streamHttpConfig.getName(), initResult);
                } catch (Exception e) {
                    log.info("❌ {} http stream mcp init fail: {}", streamHttpConfig.getName(), McpInitFailure.reason(e));
                }
            } else {
                log.info("⚠️ exist http stream mcp is null...");
            }
        }

        return List.of(SyncMcpToolCallbackProvider.builder()
                .mcpClients(mcpSyncClients).build()
                .getToolCallbacks());
    }
}
