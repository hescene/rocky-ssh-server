package cn.syo.domain.agent.service.workspace;

import cn.syo.domain.agent.service.armory.matter.mcp.server.RemoteTerminalToolService;
import cn.syo.domain.agent.service.armory.matter.patch.MySpringAI;
import cn.syo.domain.agent.service.chat.DropPartialSessionService;
import cn.syo.domain.agent.service.tool.ToolContextKeys;
import com.google.adk.agents.LlmAgent;
import com.google.adk.agents.RunConfig;
import com.google.adk.events.Event;
import com.google.adk.events.EventActions;
import com.google.adk.runner.Runner;
import com.google.adk.sessions.InMemorySessionService;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import reactor.core.publisher.Flux;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TerminalBindingTest {
    private Event event(String id, String author, String terminal) {
        var delta = new ConcurrentHashMap<String, Object>();
        delta.put(ToolContextKeys.LABEL_SESSION_KEY, terminal);
        return Event.builder().id(Event.generateEventId()).invocationId(id).author(author)
                .actions(EventActions.builder().stateDelta(delta).build()).build();
    }

    @Test
    void ignoresOtherTurnsAndModelEvents() {
        var events = List.of(event("1", "user", "A"), event("2", "user", "B"), event("1", "model", "C"));
        assertEquals(Optional.of("A"), WorkspaceBeforeModelCallback.terminalForTurn(events, "1"));
        assertEquals(Optional.of("B"), WorkspaceBeforeModelCallback.terminalForTurn(events, "2"));
    }

    @Test
    void doesNotReuseAnEarlierTerminal() {
        var events = List.of(event("1", "user", "A"), event("2", "user", ""));
        assertEquals(Optional.empty(), WorkspaceBeforeModelCallback.terminalForTurn(events, "2"));
        assertEquals(Optional.empty(), WorkspaceBeforeModelCallback.terminalForTurn(events, "3"));
    }

    @Test
    void runnerIsolatesTerminalAcrossTurnsOfOneChat(@TempDir Path dir) {
        var contexts = new ArrayList<Map<String, Object>>();
        StreamingChatModel model = prompt -> {
            contexts.add(((ToolCallingChatOptions) prompt.getOptions()).getToolContext());
            return Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("ok")))));
        };
        var registry = new WorkspaceRegistry();
        registry.set("chat", dir.toString());
        var agent = LlmAgent.builder().name("test_agent").model(new MySpringAI(model, "test"))
                .beforeModelCallback(new WorkspaceBeforeModelCallback(registry)).build();
        var sessions = new DropPartialSessionService(new InMemorySessionService());
        sessions.createSession("app", "client", new ConcurrentHashMap<>(), "chat").blockingGet();
        var runner = new Runner(agent, "app", null, sessions, null);
        var config = RunConfig.builder().setStreamingMode(RunConfig.StreamingMode.SSE).build();
        for (String key : List.of("A", "B", "")) {
            runner.runAsync("client", "chat", Content.fromParts(Part.fromText("hello")), config,
                    Map.of(ToolContextKeys.LABEL_SESSION_KEY, key, ToolContextKeys.TURN_ID, "turn-" + key)).blockingSubscribe();
        }
        assertEquals(3, contexts.size());
        assertEquals("turn-A", contexts.get(0).get(ToolContextKeys.TURN_ID));
        assertEquals("turn-B", contexts.get(1).get(ToolContextKeys.TURN_ID));
        assertEquals("A", contexts.get(0).get(ToolContextKeys.SESSION_KEY));
        assertEquals("B", contexts.get(1).get(ToolContextKeys.SESSION_KEY));
        assertFalse(contexts.get(2).containsKey(ToolContextKeys.SESSION_KEY));
        var result = new RemoteTerminalToolService().runCommand("pwd", null, null,
                new ToolContext(contexts.get(2)));
        assertEquals("session_unavailable", result.error());
    }
}
