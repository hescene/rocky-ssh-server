package cn.syo.trigger.http.controller;

import cn.syo.api.model.resp.SessionInfoRespVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.adk.events.Event;
import com.google.adk.events.EventActions;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.FunctionCall;
import com.google.genai.types.FunctionResponse;
import com.google.genai.types.Part;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SessionHistoryViewTest {

    @Test
    void projectsOnlyUserAndFinalVisibleAssistantText() throws Exception {
        Event user = Event.builder()
                .id(Event.generateEventId())
                .author("user")
                .content(Content.builder()
                        .role("user")
                        .parts(List.of(Part.fromText("请检查服务状态")))
                        .build())
                .build();

        Event partial = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .partial(true)
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(Part.fromText("PARTIAL_SECRET")))
                        .build())
                .build();

        Event answerWithToolCall = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .partial(false)
                .actions(EventActions.builder()
                        .stateDelta(Map.<String, Object>of("sessionKey", "STATE_DELTA_SECRET"))
                        .build())
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(
                                Part.builder().text("THOUGHT_SECRET").thought(true).build(),
                                Part.builder().functionCall(FunctionCall.builder()
                                        .name("run_command")
                                        .args(Map.of("command", "TOOL_ARGUMENT_SECRET"))
                                        .build()).build(),
                                Part.fromText("检查结果："),
                                Part.fromText("服务正常。")))
                        .build())
                .build();

        Event toolResponse = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("user")
                        .parts(List.of(Part.builder()
                                .functionResponse(FunctionResponse.builder()
                                        .name("run_command")
                                        .response(Map.of("output", "TOOL_RESPONSE_SECRET"))
                                        .build())
                                .build()))
                        .build())
                .build();

        Event systemPrompt = Event.builder()
                .id(Event.generateEventId())
                .author("system")
                .content(Content.builder()
                        .role("system")
                        .parts(List.of(Part.fromText("SYSTEM_PROMPT_SECRET")))
                        .build())
                .build();

        Event finalAnswer = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(Part.fromText("最终答案")))
                        .build())
                .build();

        Session session = Session.builder("session-1")
                .state(Map.<String, Object>of("sessionKey", "SESSION_STATE_SECRET"))
                .events(List.of(user, partial, answerWithToolCall, toolResponse, systemPrompt, finalAnswer))
                .build();

        List<SessionInfoRespVO.Message> messages = SessionHistoryView.from(session);

        assertEquals(List.of("user", "assistant", "assistant"),
                messages.stream().map(SessionInfoRespVO.Message::getRole).toList());
        assertEquals(List.of("请检查服务状态", "检查结果：服务正常。", "最终答案"),
                messages.stream().map(SessionInfoRespVO.Message::getText).toList());

        String json = new ObjectMapper().writeValueAsString(messages);
        assertFalse(json.contains("PARTIAL_SECRET"));
        assertFalse(json.contains("THOUGHT_SECRET"));
        assertFalse(json.contains("TOOL_ARGUMENT_SECRET"));
        assertFalse(json.contains("TOOL_RESPONSE_SECRET"));
        assertFalse(json.contains("SYSTEM_PROMPT_SECRET"));
        assertFalse(json.contains("STATE_DELTA_SECRET"));
        assertFalse(json.contains("SESSION_STATE_SECRET"));
        assertFalse(json.contains("sessionKey"));
    }

    @Test
    void includesFinalAnswerWhenPartialFlagIsAbsent() {
        Event finalAnswer = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(Part.fromText("最终答案")))
                        .build())
                .build();
        Session session = Session.builder("session-1")
                .events(List.of(finalAnswer))
                .build();

        List<SessionInfoRespVO.Message> messages = SessionHistoryView.from(session);

        assertEquals(1, messages.size());
        assertEquals("assistant", messages.get(0).getRole());
        assertEquals("最终答案", messages.get(0).getText());
    }

    @Test
    void skipsInternalRolesAndAuthorlessOrNonTextEvents() {
        Event agentAuthoredUserRole = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("user")
                        .parts(List.of(Part.fromText("INTERNAL_AGENT_TEXT")))
                        .build())
                .build();
        Event systemRole = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("system")
                        .parts(List.of(Part.fromText("SYSTEM_ROLE_SECRET")))
                        .build())
                .build();
        Event thoughtOnly = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(Part.builder().text("THOUGHT_ONLY_SECRET").thought(true).build()))
                        .build())
                .build();
        Event noContent = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .build();
        Event functionCallOnly = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder()
                        .role("model")
                        .parts(List.of(Part.builder().functionCall(FunctionCall.builder()
                                .name("run_command")
                                .args(Map.of("command", "CALL_ONLY_SECRET"))
                                .build()).build()))
                        .build())
                .build();
        Event noRoleOrAuthor = Event.builder()
                .id(Event.generateEventId())
                .content(Content.builder().parts(List.of(Part.fromText("NO_SOURCE_SECRET"))).build())
                .build();

        Session session = Session.builder("session-1")
                .events(List.of(agentAuthoredUserRole, systemRole, thoughtOnly, noContent,
                        functionCallOnly, noRoleOrAuthor))
                .build();

        assertEquals(List.of(), SessionHistoryView.from(session));
    }

    @Test
    void usesAuthorWhenContentRoleIsMissing() {
        Event user = Event.builder()
                .id(Event.generateEventId())
                .author("user")
                .content(Content.builder().parts(List.of(Part.fromText("你好"))).build())
                .build();
        Event assistant = Event.builder()
                .id(Event.generateEventId())
                .author("RockySSHAgent")
                .content(Content.builder().parts(List.of(Part.fromText("你好，我在。"))).build())
                .build();
        Session session = Session.builder("session-1")
                .events(List.of(user, assistant))
                .build();

        List<SessionInfoRespVO.Message> messages = SessionHistoryView.from(session);

        assertEquals(List.of("user", "assistant"),
                messages.stream().map(SessionInfoRespVO.Message::getRole).toList());
        assertEquals(List.of("你好", "你好，我在。"),
                messages.stream().map(SessionInfoRespVO.Message::getText).toList());
    }
}
