package cn.syo.domain.agent.model.valobj.properties;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@Data
@ConfigurationProperties(prefix = "ai.agent.config", ignoreInvalidFields = true)
public class AiAgentAutoConfigProperty {
    // 是否启用AI Agent自动装配
    private boolean autoAssembleEnabled = true;

    // agent装配信息
    private Map<String, AiAgentConfigTableVO> tables;
}
