package cn.syo.trigger.http.controller;

import cn.syo.api.model.req.ClientSessionReqDTO;
import cn.syo.api.model.resp.SessionInfoRespVO;
import cn.syo.api.response.Response;
import cn.syo.domain.agent.model.valobj.ClientSessionVO;
import cn.syo.domain.agent.service.IChatService;
import cn.syo.domain.user.context.AuthContext;
import cn.syo.types.enums.ResponseCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.adk.events.Event;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.FunctionCall;
import com.google.genai.types.Part;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentServiceControllerTest {

    @Test
    void serverDirectoryListingIsNotExposed() {
        List<String> paths = Arrays.stream(AgentServiceController.class.getDeclaredMethods())
                .map(method -> AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class))
                .filter(Objects::nonNull)
                .flatMap(mapping -> Arrays.stream(mapping.path()))
                .toList();

        assertTrue(paths.contains("stream_chat"), "应能读取到控制器路由");
        assertFalse(paths.contains("query_directories"), "不得暴露服务端目录");
    }

    @Test
    void extractVisibleTextSkipsThoughtAndFunctionCallParts() {
        Event event = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(
                                Part.builder().text("The user just said hello.").thought(true).build(),
                                Part.fromText("你好！"),
                                Part.builder().functionCall(
                                        FunctionCall.builder().name("run_command").args(Map.of("command", "pwd")).build()
                                ).build(),
                                Part.fromText("我是助手。")))
                        .build())
                .build();

        assertEquals("你好！我是助手。", AgentServiceController.extractVisibleText(event));
    }

    @Test
    void extractVisibleTextReturnsEmptyForThoughtOnlyEvent() {
        Event event = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(Part.builder().text("thinking...").thought(true).build()))
                        .build())
                .build();

        assertEquals("", AgentServiceController.extractVisibleText(event));
    }

    @Test
    void queryClientSessionReturnsExistingFieldsAndProjectedMessages() throws Exception {
        Event user = Event.builder()
                .id(Event.generateEventId())
                .author("user")
                .content(Content.builder()
                        .role("user")
                        .parts(List.of(Part.fromText("你好")))
                        .build())
                .build();
        Event assistant = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(Part.fromText("你好，我在。")))
                        .build())
                .build();
        Session session = Session.builder("session-1")
                .state(Map.<String, Object>of("sessionKey", "SESSION_STATE_SECRET"))
                .events(List.of(user, assistant))
                .lastUpdateTime(Instant.ofEpochSecond(1_700_000_000L, 123_000_000L))
                .build();

        AtomicInteger calls = new AtomicInteger();
        AtomicReference<ClientSessionVO> captured = new AtomicReference<>();
        IChatService chatService = (IChatService) Proxy.newProxyInstance(
                IChatService.class.getClassLoader(),
                new Class<?>[]{IChatService.class},
                (proxy, method, args) -> {
                    if ("getClientSessions".equals(method.getName())) {
                        calls.incrementAndGet();
                        captured.set((ClientSessionVO) args[0]);
                        return List.of(session);
                    }
                    throw new AssertionError("Unexpected IChatService call: " + method.getName());
                });

        AgentServiceController controller = new AgentServiceController();
        setChatService(controller, chatService);
        AuthContext.set(42L);
        try {
            ClientSessionReqDTO request = ClientSessionReqDTO.builder()
                    .appId("app-1")
                    .agentId("agent-1")
                    .clientId("device-1")
                    .build();

            Response<List<SessionInfoRespVO>> response = controller.queryClientSession(request);

            assertEquals(ResponseCode.SUCCESS.getCode(), response.getCode());
            assertEquals(1, calls.get());
            assertEquals("app-1-agent-1", captured.get().getAppId());
            assertEquals("device-1-42", captured.get().getClientId());

            assertEquals(1, response.getData().size());
            SessionInfoRespVO sessionInfo = response.getData().get(0);
            assertEquals("app-1", sessionInfo.getAppId());
            assertEquals("agent-1", sessionInfo.getAgentId());
            assertEquals("device-1", sessionInfo.getUserId());
            assertEquals("session-1", sessionInfo.getSessionId());
            assertEquals(session.getLastUpdateTimeAsDouble(), sessionInfo.getLastUpdateTime());
            assertEquals(List.of("user", "assistant"),
                    sessionInfo.getMessages().stream().map(SessionInfoRespVO.Message::getRole).toList());
            assertEquals(List.of("你好", "你好，我在。"),
                    sessionInfo.getMessages().stream().map(SessionInfoRespVO.Message::getText).toList());

            JsonNode json = new ObjectMapper().valueToTree(response);
            JsonNode sessionJson = json.path("data").get(0);
            assertEquals(6, sessionJson.size());
            assertTrue(sessionJson.path("messages").isArray());
            assertEquals(2, sessionJson.path("messages").size());
            JsonNode messageJson = sessionJson.path("messages").get(0);
            assertEquals(2, messageJson.size());
            assertEquals("user", messageJson.path("role").asText());
            assertEquals("你好", messageJson.path("text").asText());
            assertFalse(json.toString().contains("SESSION_STATE_SECRET"));
            assertFalse(json.toString().contains("sessionKey"));
        } finally {
            AuthContext.clear();
        }
    }

    @Test
    void queryClientSessionStillRequiresAuthenticatedIdentity() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        IChatService chatService = (IChatService) Proxy.newProxyInstance(
                IChatService.class.getClassLoader(),
                new Class<?>[]{IChatService.class},
                (proxy, method, args) -> {
                    if ("getClientSessions".equals(method.getName())) {
                        calls.incrementAndGet();
                        return List.of();
                    }
                    throw new AssertionError("Unexpected IChatService call: " + method.getName());
                });
        AgentServiceController controller = new AgentServiceController();
        setChatService(controller, chatService);
        AuthContext.clear();

        Response<List<SessionInfoRespVO>> response = controller.queryClientSession(ClientSessionReqDTO.builder()
                .appId("app-1")
                .agentId("agent-1")
                .clientId("device-1")
                .build());

        assertEquals(ResponseCode.UN_ERROR.getCode(), response.getCode());
        assertEquals(0, calls.get());
    }

    @Test
    void queryClientSessionIncludesEmptyMessagesArrayForSessionWithoutVisibleText() throws Exception {
        Event partial = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .partial(true)
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(Part.fromText("partial answer")))
                        .build())
                .build();
        Session session = Session.builder("session-1")
                .events(List.of(partial))
                .build();
        IChatService chatService = (IChatService) Proxy.newProxyInstance(
                IChatService.class.getClassLoader(),
                new Class<?>[]{IChatService.class},
                (proxy, method, args) -> {
                    if ("getClientSessions".equals(method.getName())) {
                        return List.of(session);
                    }
                    throw new AssertionError("Unexpected IChatService call: " + method.getName());
                });
        AgentServiceController controller = new AgentServiceController();
        setChatService(controller, chatService);
        AuthContext.set(42L);
        try {
            Response<List<SessionInfoRespVO>> response = controller.queryClientSession(ClientSessionReqDTO.builder()
                    .appId("app-1")
                    .agentId("agent-1")
                    .clientId("device-1")
                    .build());

            assertEquals(ResponseCode.SUCCESS.getCode(), response.getCode());
            assertTrue(response.getData().get(0).getMessages().isEmpty());
            JsonNode messages = new ObjectMapper().valueToTree(response).path("data").get(0).path("messages");
            assertTrue(messages.isArray());
            assertEquals(0, messages.size());
        } finally {
            AuthContext.clear();
        }
    }

    private static void setChatService(AgentServiceController controller, IChatService chatService) throws Exception {
        Field field = AgentServiceController.class.getDeclaredField("chatService");
        field.setAccessible(true);
        field.set(controller, chatService);
    }
}
