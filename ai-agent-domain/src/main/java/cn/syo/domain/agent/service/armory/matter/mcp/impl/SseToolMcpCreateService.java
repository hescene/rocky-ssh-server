package cn.syo.domain.agent.service.armory.matter.mcp.impl;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.service.armory.matter.mcp.IToolMcpCreateService;
import com.networknt.schema.utils.StringUtils;
import io.jsonwebtoken.lang.Collections;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.net.URL;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * @author syo
 * @description sse Mcp工具服务
 * @date 2026-10-21 15:18
 */
@Slf4j
@Service
public class SseToolMcpCreateService implements IToolMcpCreateService {
    @Override
    public List<ToolCallback> buildToolCallbacks(AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp) {

        List<AiAgentConfigTableVO.AgentModule.ToolMcp.SSEServerParameters> sseConfigs = toolMcp.getSse();
        List<McpSyncClient> mcpSyncClients = new ArrayList<>();

        // 如果未配置则返回空列表
        if (Collections.isEmpty(sseConfigs)) {
            return java.util.Collections.emptyList();
        }

        for (var sseToolConfig : sseConfigs) {
            if (null != sseToolConfig) {
                try {
                    log.info("\uD83D\uDE80 {} tool sse mcp 开始初始化", sseToolConfig.getName());
                    String originalBaseUri = sseToolConfig.getBaseUri();
                    String originalEndpoint = sseToolConfig.getSseEndpoint();

                    String sseEndpoint = originalEndpoint;
                    String baseUri = originalBaseUri;

                    // 如果用户没给endpoint
                    if (StringUtils.isBlank(originalEndpoint)) {
                        URL url = new URL(originalBaseUri);
                        String host = url.getHost();
                        int port = url.getPort();
                        String protocol = url.getProtocol();

                        baseUri = port == -1 ? protocol + "://" + host : protocol + "://" + host + ":" + port;

                        int index = originalBaseUri.indexOf(baseUri);
                        if (index != -1) {
                            sseEndpoint = originalBaseUri.substring(index + baseUri.length());
                        }
                    }
                    sseEndpoint = StringUtils.isBlank(sseEndpoint) ? "/sse" : sseEndpoint;

                    HttpClientSseClientTransport sseClientTransport = HttpClientSseClientTransport
                            .builder(baseUri)
                            .sseEndpoint(sseEndpoint)
                            .build();

                    McpSyncClient mcpSyncClient = McpClient
                            .sync(sseClientTransport)
                            .requestTimeout(Duration.ofMillis(sseToolConfig.getRequestTimeout()))
                            .build();

                    McpSchema.InitializeResult initialize = mcpSyncClient.initialize();

                    mcpSyncClients.add(mcpSyncClient);
                    log.info("✅ {} tool sse mcp init {}...", sseToolConfig.getName(), initialize);
                } catch (Exception e) {
                    log.info("❌ {} tool sse mcp init fail: {}", sseToolConfig.getName(), e.getCause().toString());
                }
            } else {
                log.info("⚠️ exist tool sse mcp is null...");
            }
        }

        return List.of(SyncMcpToolCallbackProvider.builder()
                .mcpClients(mcpSyncClients).build()
                .getToolCallbacks());
    }
}