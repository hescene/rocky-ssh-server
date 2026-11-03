package cn.syo.config;

import cn.syo.domain.agent.service.armory.matter.mcp.server.FileToolService;
import cn.syo.domain.agent.service.armory.matter.mcp.server.MyTestMcpService;
import cn.syo.domain.agent.service.armory.matter.mcp.server.RemoteTerminalToolService;
import cn.syo.domain.agent.service.armory.matter.mcp.server.TerminalToolService;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author syo
 * @description 本地Mcp工具配置类
 * @date 2026-10-21 20:02
 */
@Configuration
public class LocalMcpToolConfig {
    @Bean("myToolCallbackProvider")
    public ToolCallbackProvider testTools(MyTestMcpService testService) {
        return MethodToolCallbackProvider.builder().toolObjects(testService).build();
    }

    @Bean("fileToolCallbackProvider")
    public ToolCallbackProvider fileTools(FileToolService fileToolService) {
        return MethodToolCallbackProvider.builder().toolObjects(fileToolService).build();
    }

    @Bean("terminalToolCallbackProvider")
    public ToolCallbackProvider terminalTools(TerminalToolService terminalToolService) {
        return MethodToolCallbackProvider.builder().toolObjects(terminalToolService).build();
    }
    
    @Bean("remoteTerminalToolCallbackProvider")
    public ToolCallbackProvider remoteTerminalTools(RemoteTerminalToolService remoteTerminalToolService) {
        return MethodToolCallbackProvider.builder().toolObjects(remoteTerminalToolService).build();
    }
}
