package cn.syo.domain.agent.model.valobj.properties;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description Ai Agent App 自动静态装配属性VO
 * @date 2026-11-02 00:25
 */
@Data
@ConfigurationProperties(prefix = "ai.agent.config", ignoreInvalidFields = true)
public class AiAgentAutoConfigProperty {
    // 是否启用AI Agent自动装配
    private boolean autoAssembleEnabled = true;

    // 开启自动静态装配的 Agent App列表
    private List<String> assembleAgentAppList;

    // Agent App装配信息
    private Map<String, AiAgentConfigTableVO> tables;
}
