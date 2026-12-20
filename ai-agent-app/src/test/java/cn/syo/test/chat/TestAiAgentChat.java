package cn.syo.test.chat;


import cn.syo.domain.agent.model.entity.ChatCommandEntity;
import cn.syo.domain.agent.model.entity.ChatResultEntity;
import cn.syo.domain.agent.model.entity.StreamChatResultEntity;
import cn.syo.domain.agent.service.IChatService;
import com.google.adk.events.Event;
import io.reactivex.rxjava3.core.Flowable;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.util.MimeTypeUtils;

import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.List;

@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TestAiAgentChat {

    @Resource
    IChatService chatService;

    @Value("classpath:dog.png")
    private org.springframework.core.io.Resource imageResource;

    @Test
    public void test_chatWithSession() {
        String appId = "CommonAgentApp";
        String agentId = "CommonAgent";
        String userId = "syo";
        String userMsg = "SpringBoot常见的注解及其作用?";
        ChatResultEntity chatResultEntity = chatService.chatWithNewSession(appId, agentId, userId, userMsg);
        log.info("创建的sessionId: {}", chatResultEntity.getSessionId());
        log.info("测试结果: {}", chatResultEntity.getOutputs());

        String newUserMsg = "如果我想把yml中的配置加载到类并交给Spring容器管理如何操作？";
        ChatResultEntity newChatResultEntity = chatService.chatWithSpecificSession(appId, agentId, userId, chatResultEntity.getSessionId(), newUserMsg);
        log.info("复用的sessionId: {}", newChatResultEntity.getSessionId());
        log.info("测试结果: {}", newChatResultEntity.getOutputs());
    }

    @Test
    public void test_streamChatWithSession() {
        String appId = "CommonAgentApp";
        String agentId = "CommonAgent";
        String userId = "syo";
        String userMsg = "SpringBoot常见的注解及其作用?";
        StreamChatResultEntity streamChatResultEntity = chatService.streamChatWithNewSession(appId, agentId, userId, userMsg);

        Flowable<Event> event = streamChatResultEntity.getEvent();

        event.blockingForEach(x -> {
            System.out.print(x.stringifyContent());
            System.out.flush();
        });
    }

//    @Test
//    public void test_multiMediaChatWithSession() throws IOException {
//        String appId = "CommonAgentApp";
//        String agentId = "CommonAgent";
//        String userId = "syo";
//        String userMsg = "请描述图中的内容?";
//        ChatResultEntity chatResultEntity = chatService.chatWithNewSession(
//                ChatCommandEntity.builder()
//                        .agentAppId(appId)
//                        .agentId(agentId)
//                        .userId(userId)
//                        .textList(List.of(new ChatCommandEntity.Content.Text(userMsg)))
//                        .fileList(List.of())
//                        .inlineDataList(List.of(new ChatCommandEntity.Content.InlineData(imageResource.getContentAsByteArray(), MimeTypeUtils.IMAGE_PNG_VALUE)))
//                        .build()
//        );
//
//        System.out.println(chatResultEntity.getOutputs());
//    }
//
//    @Test
//    public void test_streamMultiMediaChatWithSession() throws IOException {
//        String appId = "CommonAgentApp";
//        String agentId = "CommonAgent";
//        String userId = "syo";
//        String userMsg = "请描述图中的内容?";
//        StreamChatResultEntity streamChatResultEntity = chatService.streamChatWithNewSession(
//                ChatCommandEntity.builder()
//                        .agentAppId(appId)
//                        .agentId(agentId)
//                        .userId(userId)
//                        .textList(List.of(new ChatCommandEntity.Content.Text(userMsg)))
//                        .fileList(List.of())
//                        .inlineDataList(List.of(new ChatCommandEntity.Content.InlineData(imageResource.getContentAsByteArray(), MimeTypeUtils.IMAGE_PNG_VALUE)))
//                        .build()
//        );
//
//        Flowable<Event> event = streamChatResultEntity.getEvent();
//
//        event.blockingForEach(x -> {
//            System.out.print(x.stringifyContent());
//            System.out.flush();
//        });
//    }
}
