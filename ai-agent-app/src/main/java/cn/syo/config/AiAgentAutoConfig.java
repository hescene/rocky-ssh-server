package cn.syo.config;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.IArmoryService;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Configuration;
import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description Ai Agent 自动配置类
 * @date 2026-10-21 20:03
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(AiAgentAutoConfigProperty.class)
public class AiAgentAutoConfig implements ApplicationListener<ApplicationReadyEvent> {

    @Resource
    private AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    private IArmoryService armoryService;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        // 如果开启自动装配才生效
        if (aiAgentAutoConfigProperty.isAutoAssembleEnabled()) {
            Map<String, AiAgentConfigTableVO> agentAppTables = aiAgentAutoConfigProperty.getTables();
            agentAppTables.forEach((key, value) -> {
                if (!key.equals(value.getAgentApp().getId())) {
                    throw new RuntimeException("❌ 配置校验错误, 装配的AppId上下文应需要保持一致!");
                }
            });

            List<AiAgentConfigTableVO> agentAppList = aiAgentAutoConfigProperty.getTables().values().stream().toList();
            armoryService.acceptArmoryAgents(agentAppList);
        } else {
            log.warn("⚠️ Agent 自动装配未开启!");
        }
    }
}
