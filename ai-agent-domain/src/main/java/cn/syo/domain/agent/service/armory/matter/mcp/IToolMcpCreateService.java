package cn.syo.domain.agent.service.armory.matter.mcp;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;

/**
 * @author syo
 * @description Mcp工具创建服务
 * @date 2026-10-21 15:10
 */
public interface IToolMcpCreateService {
    /**
     * @param toolMcp 配置大的Mcp工具服务
     * @return 回调列表
     */
    List<ToolCallback> buildToolCallbacks(AiAgentConfigTableVO.AgentModule.ToolMcp toolMcp);
}
