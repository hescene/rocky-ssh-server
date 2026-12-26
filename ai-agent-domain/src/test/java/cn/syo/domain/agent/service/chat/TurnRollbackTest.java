package cn.syo.domain.agent.service.chat;

import cn.syo.domain.agent.service.armory.matter.patch.MySpringAI;
import cn.syo.domain.agent.service.workspace.WorkspaceBeforeModelCallback;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import com.google.adk.agents.LlmAgent;
import com.google.adk.agents.RunConfig;
import com.google.adk.runner.Runner;
import com.google.adk.sessions.InMemorySessionService;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import io.reactivex.rxjava3.disposables.Disposable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TurnRollbackTest {

    private static final RunConfig SSE_CONFIG = RunConfig.builder()
            .setStreamingMode(RunConfig.StreamingMode.SSE)
            .build();

    private static Runner createRunner(StreamingChatModel model, DropPartialSessionService sessions, Path dir) {
        WorkspaceRegistry registry = new WorkspaceRegistry();
        registry.set("chat", dir.toString());
        LlmAgent agent = LlmAgent.builder()
                .name("test_agent")
                .model(new MySpringAI(model, "test"))
                .beforeModelCallback(new WorkspaceBeforeModelCallback(registry))
                .build();
        sessions.createSession("app", "client", new ConcurrentHashMap<>(), "chat").blockingGet();
        return new Runner(agent, "app", null, sessions, null);
    }

    @Test
    void normalCompletionKeepsEvents(@TempDir Path dir) {
        DropPartialSessionService sessions = new DropPartialSessionService(new InMemorySessionService());
        StreamingChatModel model = prompt -> Flux.just(
                new ChatResponse(List.of(new Generation(new AssistantMessage("hi")))));
        Runner runner = createRunner(model, sessions, dir);

        ChatService.withTurnTracking(sessions, "chat", () ->
                runner.runAsync("client", "chat", Content.fromParts(Part.fromText("hello")), SSE_CONFIG, Map.of()))
                .blockingSubscribe();

        Session session = sessions.getSession("app", "client", "chat", java.util.Optional.empty()).blockingGet();
        assertEquals(2, session.events().size());
    }

    @Test
    void cancelRollsBackIncompleteUserTurnSoNextTurnDoesNotSeeCancelledCommand(@TempDir Path dir) throws Exception {
        DropPartialSessionService sessions = new DropPartialSessionService(new InMemorySessionService());
        List<Prompt> seenPrompts = new ArrayList<>();
        CountDownLatch secondTurnStarted = new CountDownLatch(1);
        AtomicInteger callCount = new AtomicInteger(0);

        StreamingChatModel model = prompt -> {
            seenPrompts.add(prompt);
            int idx = callCount.getAndIncrement();
            if (idx == 0) {
                return Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("hi")))));
            }
            if (idx == 1) {
                secondTurnStarted.countDown();
                return Flux.never();
            }
            return Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("containers listed")))));
        };
        Runner runner = createRunner(model, sessions, dir);

        // 第 1 轮正常完成
        ChatService.withTurnTracking(sessions, "chat", () ->
                runner.runAsync("client", "chat", Content.fromParts(Part.fromText("hello")), SSE_CONFIG, Map.of()))
                .blockingSubscribe();

        // 第 2 轮发送 sleep 20 并在执行中途取消（模拟点击停止）
        Disposable disposable = ChatService.withTurnTracking(sessions, "chat", () ->
                runner.runAsync("client", "chat", Content.fromParts(Part.fromText("sleep 20")), SSE_CONFIG, Map.of()))
                .subscribe(event -> {}, err -> {});
        assertTrue(secondTurnStarted.await(3, TimeUnit.SECONDS));
        disposable.dispose();

        Session afterCancel = sessions.getSession("app", "client", "chat", java.util.Optional.empty()).blockingGet();
        assertEquals(2, afterCancel.events().size());
        assertFalse(afterCancel.events().stream().anyMatch(e -> e.stringifyContent().contains("sleep 20")));

        // 第 3 轮发送 docker ps，模型历史中不应残留已取消的 sleep 20
        ChatService.withTurnTracking(sessions, "chat", () ->
                runner.runAsync("client", "chat", Content.fromParts(Part.fromText("docker ps")), SSE_CONFIG, Map.of()))
                .blockingSubscribe();

        assertEquals(3, seenPrompts.size());
        String thirdPromptText = seenPrompts.get(2).getInstructions().stream()
                .map(m -> m.getText() == null ? "" : m.getText())
                .reduce("", (a, b) -> a + "\n" + b);
        assertFalse(thirdPromptText.contains("sleep 20"));
        assertTrue(thirdPromptText.contains("docker ps"));
    }

    @Test
    void downstreamWriteFailureTriggersCancelRollback(@TempDir Path dir) {
        DropPartialSessionService sessions = new DropPartialSessionService(new InMemorySessionService());
        StreamingChatModel model = prompt -> Flux.just(
                new ChatResponse(List.of(new Generation(new AssistantMessage("partial chunk")))));
        Runner runner = createRunner(model, sessions, dir);

        ChatService.withTurnTracking(sessions, "chat", () ->
                runner.runAsync("client", "chat", Content.fromParts(Part.fromText("sleep 20")), SSE_CONFIG, Map.of()))
                .subscribe(
                        event -> {
                            throw new UncheckedIOException(new IOException("Broken pipe"));
                        },
                        err -> {});

        Session afterDisconnect = sessions.getSession("app", "client", "chat", java.util.Optional.empty()).blockingGet();
        assertEquals(0, afterDisconnect.events().size());
    }

    @Test
    void errorRollsBackIncompleteTurn(@TempDir Path dir) {
        DropPartialSessionService sessions = new DropPartialSessionService(new InMemorySessionService());
        StreamingChatModel model = prompt -> Flux.error(new RuntimeException("upstream error"));
        Runner runner = createRunner(model, sessions, dir);

        ChatService.withTurnTracking(sessions, "chat", () ->
                runner.runAsync("client", "chat", Content.fromParts(Part.fromText("sleep 20")), SSE_CONFIG, Map.of()))
                .subscribe(event -> {}, err -> {});

        Session afterError = sessions.getSession("app", "client", "chat", java.util.Optional.empty()).blockingGet();
        assertEquals(0, afterError.events().size());
    }
}
