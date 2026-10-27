package cn.syo.domain.agent.service.armory.matter.skill.impl;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.service.armory.matter.skill.ISkillCreateService;
import cn.syo.types.common.Constants;
import io.jsonwebtoken.lang.Collections;
import lombok.extern.slf4j.Slf4j;
import org.springaicommunity.agent.tools.SkillsTool;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

@Slf4j
@Service
public class SkillCreateService implements ISkillCreateService {
    @Override
    public List<ToolCallback> buildToolCallbacks(List<AiAgentConfigTableVO.AgentModule.Skill> skills) {
        if (Collections.isEmpty(skills)) {
            return java.util.Collections.emptyList();
        }

        SkillsTool.Builder builder = SkillsTool.builder();
        boolean added = false;
        for (var skill : skills) {
            if (Objects.equals(skill.getType(), Constants.SkillOriginType.DIR)) {
                builder.addSkillsDirectory(skill.getPath());
                added = true;
            } else if (Objects.equals(skill.getType(), Constants.SkillOriginType.RESOURCE)) {
                builder.addSkillsResource(new ClassPathResource(skill.getPath()));
                added = true;
            }
        }

        if (!added) {
            log.warn("⚠️ 没有可用的 skill 配置");
            return java.util.Collections.emptyList();
        }

        return List.of(builder.build());
    }
}