package cn.syo.domain.agent.service.armory.matter.patch;

import cn.syo.domain.agent.service.tool.ToolContextKeys;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import com.google.adk.models.LlmRequest;
import com.google.adk.models.LlmResponse;
import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.Part;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import reactor.core.publisher.Flux;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MySpringAIOptionsTest {

    private static ToolCallback dummyTool(String name) {
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder()
                        .name(name)
                        .description("test tool")
                        .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                        .build();
            }

            @Override
            public String call(String toolInput) {
                return "ok";
            }
        };
    }

    private static ChatModel capturingModel(OpenAiChatOptions defaultOptions, AtomicReference<Prompt> captured) {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                captured.set(prompt);
                return new ChatResponse(List.of(new Generation(new AssistantMessage("ok"))));
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                captured.set(prompt);
                return Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("ok")))));
            }

            @Override
            public ChatOptions getOptions() {
                return defaultOptions;
            }

            @Override
            public ChatOptions getDefaultOptions() {
                return defaultOptions;
            }
        };
    }

    @Test
    void preservesDefaultModelToolsAndEndpointWhenPromptHasNoAdkOptions(@TempDir Path dir) {
        ToolCallback runCommand = dummyTool("run_command");
        OpenAiChatOptions defaults = OpenAiChatOptions.builder()
                .baseUrl("https://api.deepseek.com")
                .apiKey("test-key")
                .model("deepseek-flash")
                .temperature(0.7)
                .toolCallbacks(List.of(runCommand))
                .build();

        AtomicReference<Prompt> captured = new AtomicReference<>();
        MySpringAI llm = new MySpringAI(capturingModel(defaults, captured));

        LlmRequest request = LlmRequest.builder()
                .contents(List.of(Content.fromParts(Part.fromText("hello"))))
                .config(GenerateContentConfig.builder()
                        .labels(Map.of(
                                WorkspaceRegistry.LABEL_KEY, dir.toString(),
                                ToolContextKeys.LABEL_CLIENT_ID, "client-1",
                                ToolContextKeys.LABEL_SESSION_KEY, "tab-a",
                                ToolContextKeys.TURN_ID, "turn-1"))
                        .build())
                .build();

        llm.generateContent(request, true).blockingLast();

        Prompt prompt = captured.get();
        assertNotNull(prompt);
        OpenAiChatOptions actual = assertInstanceOf(OpenAiChatOptions.class, prompt.getOptions());
        assertEquals("deepseek-flash", actual.getModel());
        assertEquals("https://api.deepseek.com", actual.getBaseUrl());
        assertEquals("test-key", actual.getApiKey());
        assertEquals(0.7, actual.getTemperature());
        assertEquals(1, actual.getToolCallbacks().size());
        assertEquals("run_command", actual.getToolCallbacks().get(0).getToolDefinition().name());
        assertEquals("client-1", actual.getToolContext().get(ToolContextKeys.CLIENT_ID));
        assertEquals("tab-a", actual.getToolContext().get(ToolContextKeys.SESSION_KEY));
        assertEquals("turn-1", actual.getToolContext().get(ToolContextKeys.TURN_ID));
    }

    @Test
    void overlaysAdkGenerationConfigWithoutDroppingDefaultModelOrTools(@TempDir Path dir) {
        ToolCallback runCommand = dummyTool("run_command");
        OpenAiChatOptions defaults = OpenAiChatOptions.builder()
                .baseUrl("https://api.deepseek.com")
                .apiKey("test-key")
                .model("deepseek-v4-pro")
                .temperature(0.7)
                .toolCallbacks(List.of(runCommand))
                .build();

        AtomicReference<Prompt> captured = new AtomicReference<>();
        MySpringAI llm = new MySpringAI(capturingModel(defaults, captured));

        LlmRequest request = LlmRequest.builder()
                .contents(List.of(Content.fromParts(Part.fromText("hi"))))
                .config(GenerateContentConfig.builder()
                        .labels(Map.of(WorkspaceRegistry.LABEL_KEY, dir.toString()))
                        .temperature(0.2f)
                        .maxOutputTokens(256)
                        .build())
                .build();

        llm.generateContent(request, false).blockingLast();

        OpenAiChatOptions actual = assertInstanceOf(OpenAiChatOptions.class, captured.get().getOptions());
        assertEquals("deepseek-v4-pro", actual.getModel());
        assertEquals(0.2, actual.getTemperature(), 1e-6);
        assertEquals(256, actual.getMaxTokens());
        assertEquals(1, actual.getToolCallbacks().size());
    }

    @Test
    void clearsStaleTerminalAndTurnFromDefaultToolContext(@TempDir Path dir) {
        OpenAiChatOptions defaults = OpenAiChatOptions.builder()
                .model("deepseek-flash")
                .toolContext(Map.of(
                        ToolContextKeys.SESSION_KEY, "stale-tab",
                        ToolContextKeys.TURN_ID, "stale-turn",
                        "customKey", "keep-me"))
                .build();

        AtomicReference<Prompt> captured = new AtomicReference<>();
        MySpringAI llm = new MySpringAI(capturingModel(defaults, captured));

        LlmRequest request = LlmRequest.builder()
                .contents(List.of(Content.fromParts(Part.fromText("hi"))))
                .config(GenerateContentConfig.builder()
                        .labels(Map.of(WorkspaceRegistry.LABEL_KEY, dir.toString()))
                        .build())
                .build();

        llm.generateContent(request, true).blockingLast();

        OpenAiChatOptions actual = assertInstanceOf(OpenAiChatOptions.class, captured.get().getOptions());
        assertEquals("deepseek-flash", actual.getModel());
        assertFalse(actual.getToolContext().containsKey(ToolContextKeys.SESSION_KEY));
        assertFalse(actual.getToolContext().containsKey(ToolContextKeys.TURN_ID));
        assertEquals("keep-me", actual.getToolContext().get("customKey"));
    }

    @Test
    void trimsCumulativeReasoningContentInStreamingAndSeparatesThoughtFromText(@TempDir Path dir) {
        ChatResponse c1 = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().content("")
                        .properties(Map.of("id", "resp-1", "index", 0, "reasoningContent", "The"))
                        .build())));
        ChatResponse c2 = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().content("")
                        .properties(Map.of("id", "resp-1", "index", 0, "reasoningContent", "The user"))
                        .build())));
        ChatResponse c3 = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().content("你好")
                        .properties(Map.of("id", "resp-1", "index", 0, "reasoningContent", "The user"))
                        .build())));
        ChatResponse c4 = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().content("！")
                        .properties(Map.of("id", "resp-1", "index", 0, "reasoningContent", "The user"))
                        .build())));

        StreamingChatModel streamingModel = prompt -> Flux.just(c1, c2, c3, c4);
        MySpringAI llm = new MySpringAI(streamingModel, "deepseek-flash");

        LlmRequest request = LlmRequest.builder()
                .contents(List.of(Content.fromParts(Part.fromText("你好"))))
                .config(GenerateContentConfig.builder()
                        .labels(Map.of(WorkspaceRegistry.LABEL_KEY, dir.toString()))
                        .build())
                .build();

        List<LlmResponse> responses = llm.generateContent(request, true).toList().blockingGet();
        assertEquals(5, responses.size());

        List<Part> p0 = responses.get(0).content().orElseThrow().parts().orElseThrow();
        assertEquals(1, p0.size());
        assertEquals("The", p0.get(0).text().orElse(""));
        assertEquals(true, p0.get(0).thought().orElse(false));

        List<Part> p1 = responses.get(1).content().orElseThrow().parts().orElseThrow();
        assertEquals(1, p1.size());
        assertEquals(" user", p1.get(0).text().orElse(""));
        assertEquals(true, p1.get(0).thought().orElse(false));

        List<Part> p2 = responses.get(2).content().orElseThrow().parts().orElseThrow();
        assertEquals(1, p2.size());
        assertEquals("你好", p2.get(0).text().orElse(""));
        assertFalse(p2.get(0).thought().orElse(false));

        List<Part> p3 = responses.get(3).content().orElseThrow().parts().orElseThrow();
        assertEquals(1, p3.size());
        assertEquals("！", p3.get(0).text().orElse(""));
        assertFalse(p3.get(0).thought().orElse(false));

        LlmResponse aggregated = responses.get(4);
        assertFalse(aggregated.partial().orElse(true));
        List<Part> finalParts = aggregated.content().orElseThrow().parts().orElseThrow();
        assertEquals(2, finalParts.size());
        assertEquals("The user", finalParts.get(0).text().orElse(""));
        assertEquals(true, finalParts.get(0).thought().orElse(false));
        assertEquals("你好！", finalParts.get(1).text().orElse(""));
        assertFalse(finalParts.get(1).thought().orElse(false));
    }
}
