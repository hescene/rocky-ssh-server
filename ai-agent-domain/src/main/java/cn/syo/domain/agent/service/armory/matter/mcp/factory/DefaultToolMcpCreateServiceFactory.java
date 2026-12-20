package cn.syo.domain.agent.service.armory.matter.mcp.factory;

import cn.syo.domain.agent.service.armory.matter.mcp.IToolMcpCreateService;
import cn.syo.domain.agent.service.armory.matter.mcp.impl.LocalToolMcpCreateService;
import cn.syo.domain.agent.service.armory.matter.mcp.impl.SseToolMcpCreateService;
import cn.syo.domain.agent.service.armory.matter.mcp.impl.StdioToolMcpCreateService;
import cn.syo.domain.agent.service.armory.matter.mcp.impl.StreamHttpToolMcpCreateService;
import cn.syo.types.common.Constants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

/**
 * @author syo
 * @description mcp工具服务工厂
 * @date 2026-10-21 15:42
 */
@Slf4j
@Service
public class DefaultToolMcpCreateServiceFactory {

    @Resource
    LocalToolMcpCreateService localToolMcpCreateService;

    @Resource
    SseToolMcpCreateService sseToolMcpCreateService;

    @Resource
    StdioToolMcpCreateService stdioToolMcpCreateService;

    @Resource
    StreamHttpToolMcpCreateService streamHttpToolMcpCreateService;

    /**
     * @param type Mcp服务类型
     * @return 具体的服务实现
     */
    public IToolMcpCreateService getToolMcpService(Constants.ToolMcpCreateServiceType type) {
        return switch (type) {
            case LOCAL -> localToolMcpCreateService;
            case SSE -> sseToolMcpCreateService;
            case STDIO -> stdioToolMcpCreateService;
            case STREAM_HTTP -> streamHttpToolMcpCreateService;
        };
    }
}
