package cn.syo.test.armory;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.IArmoryService;
import com.alibaba.fastjson.JSON;
import com.google.adk.agents.SequentialAgent;
import com.google.adk.events.Event;
import com.google.adk.runner.Runner;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import io.reactivex.rxjava3.core.Flowable;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.util.MimeTypeUtils;

import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description 测试Agent装配功能
 * @date 2026-10-23 00:03
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TestArmoryNode {

    @Resource
    private AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    IArmoryService armoryService;

    @Resource
    protected ApplicationContext applicationContext;

    @Value("classpath:dog.png")
    private org.springframework.core.io.Resource resource;

    /**
     * 通用的Bean注册方法
     * @param beanName  Bean名称
     * @param beanClass Bean类型
     * @param <T>       Bean类型
     */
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

        log.info("成功注册Bean: {}", beanName);
    }

    protected <T> T getBean(String beanName) {
        return (T) applicationContext.getBean(beanName);
    }

//    @Test
//    public void test_armoryNode() throws Exception {
//        Map<String, AiAgentConfigTableVO> tables = aiAgentAutoConfigProperty.getTables();
//        armoryService.acceptArmoryAgents(List.of(tables.get("JavaCodeAgent")));
//
//        SequentialAgent sequentialAgent = getBean("CodePipelineAgent");
//        AiAgentRegisterVO aiAgentRegisterVO = getBean("JavaCodeAgent-CodePipelineAgent");
//    }

    @Test
    public void test_chatAfterMainModeArmory() {
        AiAgentRegisterVO aiAgentRegisterVO = getBean("JavaCodeAgent-CodePipelineAgent");
        Runner runner =aiAgentRegisterVO.getRunner();
        String appName = aiAgentRegisterVO.getAppName();

        Session session = runner.sessionService()
                .createSession(appName, "syo")
                .blockingGet();

        Content userMsg = Content.fromParts(Part.fromText("编写快速排序"));
        Flowable<Event> asyncEvent = runner.runAsync(session.userId(), session.id(), userMsg);

        List<String> outputs = new ArrayList<>();
        asyncEvent.blockingForEach(event -> { System.out.print(event.stringifyContent()); outputs.add(event.stringifyContent());});

        System.out.println("测试结果："+ outputs);
    }

    @Test
    public void test_chatAfterAllModeArmory() {
        AiAgentRegisterVO aiAgentRegisterVO = getBean("JavaCodeAgent-CodeWriterAgent");
        Runner runner =aiAgentRegisterVO.getRunner();
        String appName = aiAgentRegisterVO.getAppName();

        Session session = runner.sessionService()
                .createSession(appName, "syo")
                .blockingGet();

        Content userMsg = Content.fromParts(Part.fromText("编写快速排序"));
        Flowable<Event> asyncEvent = runner.runAsync(session.userId(), session.id(), userMsg);

        List<String> outputs = new ArrayList<>();
        asyncEvent.blockingForEach(event -> { System.out.print(event.stringifyContent()); outputs.add(event.stringifyContent());});

        System.out.println("测试结果："+ outputs);
    }

    @Test
    public void test_chatAfterToolMcpModify() {
        AiAgentRegisterVO aiAgentRegisterVO = getBean("CommonAgentApp-CommonAgent");
        Runner runner =aiAgentRegisterVO.getRunner();
        String appName = aiAgentRegisterVO.getAppName();

        Session session = runner.sessionService()
                .createSession(appName, "syo")
                .blockingGet();

        Content userMsg = Content.fromParts(Part.fromText("调用Mcp工具，将 syo 全部变为大写"));
        Flowable<Event> asyncEvent = runner.runAsync(session.userId(), session.id(), userMsg);

        List<String> outputs = new ArrayList<>();
        asyncEvent.blockingForEach(event -> { System.out.print(event.stringifyContent()); outputs.add(event.stringifyContent());});
        System.out.println();
        System.out.println("测试结果："+ outputs);
    }

    @Test
    public void test_handlerImageMessage() throws IOException {
        AiAgentRegisterVO aiAgentRegisterVO = getBean("CommonAgentApp-CommonAgent");
        String appName = aiAgentRegisterVO.getAppName();
        Runner runner =aiAgentRegisterVO.getRunner();

        Session session = runner.sessionService()
                .createSession(appName, "syo")
                .blockingGet();

        Content userMsg = Content.fromParts(
                Part.fromText("请描述这张图片的主要内容，并说明图中物品的可能用途。"),
                Part.fromBytes(resource.getContentAsByteArray(), MimeTypeUtils.IMAGE_PNG_VALUE));

        Flowable<Event> events = runner.runAsync("syo", session.id(), userMsg);

        List<String> outputs = new ArrayList<>();
        events.blockingForEach(event -> outputs.add(event.stringifyContent()));

        log.info("测试结果:{}", JSON.toJSONString(outputs));
    }
}
