package cn.syo.domain.agent.service.armory;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.IArmoryService;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.factory.ClientSSHAgentArmoryFactory;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.armory.matter.patch.MySpringAI;
import cn.syo.domain.agent.service.armory.node.RunnerArmoryNode;
import com.google.adk.agents.LlmAgent;
import com.google.adk.plugins.BasePlugin;
import com.google.adk.runner.Runner;
import io.netty.util.internal.StringUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * @author syo
 * @description 装配服务
 * @date 2026-10-17 20:45
 */
@Slf4j
@Service
public class ArmoryService implements IArmoryService {

    @Resource
    DefaultArmoryFactory defaultArmoryFactory;

    @Resource
    ApplicationContext applicationContext;

    @Resource
    RunnerArmoryNode runnerArmoryNode;

    @Override
    public void acceptArmoryAgents(List<AiAgentConfigTableVO> agentTables) {
        log.info("🚀 开始装配所有Agent App...");
        for (var agentTable : agentTables) {
            log.info("🚀 开始装配Agent App：{}", agentTable.getAgentApp().getName());

            // 单个Agent App组装失败不影响其他Agent App继续组装
            try {
                StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> handler =
                        defaultArmoryFactory.armoryStrategyHandler();
                handler.apply(ArmoryCommandEntity.builder().aiAgentConfigTableVO(agentTable).build(), new DynamicContext());
            } catch (Exception e) {
                log.error("✅ 装配Agent App：{}失败, 失败原因: {}", agentTable.getAgentApp().getName(), e.getMessage());
            }
            // log.info("✅ 装配Agent App：{}成功...", agentTable.getAgentApp().getName());
        }
    }

    @Override
    public void acceptArmoryClientAgents(AiAgentConfigTableVO sshAgent, String clientId, String model) {
        // 1. 获取SpringBean
        OpenAiApi openAiApiBean = applicationContext.getBean("openAiApiBean", OpenAiApi.class);
        OpenAiChatModel deepseekFlashModel = applicationContext.getBean("deepseek-flash", OpenAiChatModel.class);
        OpenAiChatModel deepseekV4ProModel = applicationContext.getBean("deepseek-v4-pro", OpenAiChatModel.class);

        // 2. 装配Agent
        OpenAiChatModel selected = deepseekFlashModel;
        if (StringUtil.isNullOrEmpty(model) || (!model.equalsIgnoreCase("deepseek-flash") && !model.equalsIgnoreCase("deepseek-v4-pro"))) {
            log.warn("⚠️ 未识别到模型，界面模型切换失败，使用默认模型!");
        }

        if (model.equalsIgnoreCase("deepseek-v4-pro")) {
            selected = deepseekV4ProModel;
        }

        // 该应用目前只读取第一个Agent
        AiAgentConfigTableVO.AgentModule.Agent agentConfig = sshAgent.getAgentModule().getAgents().get(0);
        LlmAgent llmAgent = LlmAgent.builder()
                .model(new MySpringAI(selected))
                .name(agentConfig.getAgentName())
                .description(agentConfig.getDesc())
                .instruction(agentConfig.getInstruction())
                .outputKey(agentConfig.getOutputKey())
                .build();

        // 3. 获取插件
        List<String> pluginNames = sshAgent.getAgentModule().getRunnerConfig().getPlugins();
        List<BasePlugin> plugins = new ArrayList<>();

        for (var pluginName : pluginNames) {
            BasePlugin plugin = (BasePlugin) applicationContext.getBean(pluginName);
            plugins.add(plugin);
        }

        // 4. 创建Runner
        Runner runner = runnerArmoryNode.createRunner(llmAgent, "RockySSH-" + clientId, plugins);
        registerBean("RockySSH-" + clientId, Runner.class, runner);
    }

    protected synchronized <T> void registerBean(String beanName, Class<T> beanClass, T beanInstance) {
        DefaultListableBeanFactory beanFactory = (DefaultListableBeanFactory) applicationContext.getAutowireCapableBeanFactory();

        // 注册Bean
        BeanDefinitionBuilder beanDefinitionBuilder = BeanDefinitionBuilder.genericBeanDefinition(beanClass, () -> beanInstance);
        BeanDefinition beanDefinition = beanDefinitionBuilder.getRawBeanDefinition();
        beanDefinition.setScope(BeanDefinition.SCOPE_SINGLETON);

        // 如果Bean已存在，先移除
        if (beanFactory.containsBeanDefinition(beanName)) {
            beanFactory.removeBeanDefinition(beanName);
        }

        // 注册新的Bean
        beanFactory.registerBeanDefinition(beanName, beanDefinition);
        log.info("\uD83D\uDCDD 成功注册Bean: {}", beanName);
    }
}