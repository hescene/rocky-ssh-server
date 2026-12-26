package cn.syo.trigger.http.controller;

import com.google.adk.events.Event;
import com.google.genai.types.Content;
import com.google.genai.types.FunctionCall;
import com.google.genai.types.Part;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AgentServiceControllerTest {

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
}
