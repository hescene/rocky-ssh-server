package cn.syo.domain.agent.service.armory.matter.skill;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;

/**
 * @author syo
 * @description Skill工具创建服务
 * @date 2026-10-21 15:10
 */
public interface ISkillCreateService {
    /**
     * 根据装配的Skill构建工具回调
     * @param skills 装配的Skill
     * @return 工具回调
     */
    List<ToolCallback> buildToolCallbacks(List<AiAgentConfigTableVO.AgentModule.Skill> skills);
}
