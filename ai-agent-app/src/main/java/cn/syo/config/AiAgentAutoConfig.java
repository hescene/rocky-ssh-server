package cn.syo.config;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.IArmoryService;
import io.jsonwebtoken.lang.Collections;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Configuration;
import jakarta.annotation.Resource;
import java.util.ArrayList;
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

    /**
     * 应用启动后开始装配静态Node
     * @param event the event to respond to
     */
    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {

        // 需要装配的列表
        List<AiAgentConfigTableVO> agentAppList = new ArrayList<>();

        // 如果开启自动装配才生效
        if (aiAgentAutoConfigProperty.isAutoAssembleEnabled()) {

            // 获取可静态装配列表
            List<String> assembleAgentAppList = aiAgentAutoConfigProperty.getAssembleAgentAppList();
            if (Collections.isEmpty(assembleAgentAppList)) {
                log.info("️🔔 未配置AgentApp静态配置列表!");
                return ;
            }

            // 获取配置信息
            Map<String, AiAgentConfigTableVO> agentAppTables = aiAgentAutoConfigProperty.getTables();
            if (Collections.isEmpty(agentAppTables)) {
                log.error("️❌ 找不到AgentApp配置列表!");
                return ;
            }

            // 获取目标AgentApp，并抛弃其他配置AgentApp
            for (var agentAppId : assembleAgentAppList) {
                AiAgentConfigTableVO configTableVO = agentAppTables.get(agentAppId);
                if (configTableVO == null) {
                    log.warn("️⚠️ 找不到AgentApp：{}配置列表!", agentAppId);
                    continue;
                }

                // 校验key和id
                if (!agentAppId.equals(configTableVO.getAgentApp().getId())) {
                    log.warn("️❌ 配置校验失败, 装配的AgentAppId：{} 上下文应需要保持一致!", agentAppId);
                    continue;
                }

                // 放入装配列表
                agentAppList.add(configTableVO);
            }

            // 静态装配通用的
            armoryService.staticArmoryAgents(agentAppList);
        } else {
            log.warn("⚠️ AgentApp 自动静态装配未开启!");
        }
    }
}
