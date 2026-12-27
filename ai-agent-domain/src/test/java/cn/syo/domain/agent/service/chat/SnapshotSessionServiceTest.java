package cn.syo.domain.agent.service.chat;

import cn.syo.domain.agent.service.armory.matter.patch.MySpringAI;
import cn.syo.domain.agent.service.workspace.WorkspaceBeforeModelCallback;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import com.google.adk.agents.LlmAgent;
import com.google.adk.agents.RunConfig;
import com.google.adk.runner.Runner;
import cn.syo.domain.agent.repository.SessionSnapshotStore;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.StreamingChatModel;
import reactor.core.publisher.Flux;

import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SnapshotSessionServiceTest {
    private final Store db = new Store();

    private static class Store implements SessionSnapshotStore {
        final Map<Meta, String> rows = new HashMap<>();
        public List<Meta> list(String owner) {
            return rows.keySet().stream().filter(k -> k.clientId().equals(owner)).toList();
        }
        public Optional<String> load(Meta meta) { return Optional.ofNullable(rows.get(meta)); }
        public void save(Meta meta, String json) {
            if (meta.version() > 0 && !delete(meta)) throw new IllegalStateException("version conflict");
            rows.put(new Meta(meta.appId(), meta.clientId(), meta.sessionId(), meta.version() + 1), json);
        }
        public boolean delete(Meta meta) { return rows.remove(meta) != null; }
    }

    private void run(Path dir, SnapshotSessionService service, String id, String question, List<String> prompts) {
        var sessions = new DropPartialSessionService(service);
        var registry = new WorkspaceRegistry();
        registry.set(id, dir.toString());
        StreamingChatModel model = prompt -> {
            prompt.getInstructions().forEach(m -> prompts.add(m.getText()));
            return Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("answer")))));
        };
        var agent = LlmAgent.builder().name("test_agent").model(new MySpringAI(model, "test"))
                .beforeModelCallback(new WorkspaceBeforeModelCallback(registry)).build();
        var runner = new Runner(agent, "app", null, sessions, null);
        var config = RunConfig.builder().setStreamingMode(RunConfig.StreamingMode.SSE).build();
        ChatService.withTurnTracking(sessions, id, () -> runner.runAsync("owner", id,
                Content.builder().role("user").parts(List.of(Part.fromText(question))).build(),
                config, Map.of("ai.agent.sessionKey", "SECRET_TERMINAL"))).blockingSubscribe();
    }

    @Test void freshRunnerSeesCommittedContextOnly(@TempDir Path dir) {
        var first = new SnapshotSessionService(db);
        String id = first.generateSession("app", "owner");
        run(dir, first, id, "first question", new ArrayList<>());
        assertFalse(db.rows.values().iterator().next().contains("SECRET_TERMINAL"));
        var restarted = new SnapshotSessionService(db);
        assertEquals(2, restarted.getClientSession("owner", id).events().size());
        assertTrue(restarted.getClientSessionsInfo("app", "other").isEmpty());
        assertTrue(restarted.getClientSessionsInfo("another", "owner").isEmpty());
        assertFalse(restarted.removeClientSession("another", "owner", id));
        assertFalse(restarted.removeClientSession("app", "other", id));
        List<String> prompts = new ArrayList<>();
        run(dir, restarted, id, "second question", prompts);
        assertTrue(prompts.containsAll(List.of("first question", "answer", "second question")), prompts.toString());
        assertEquals(4, restarted.getClientSession("owner", id).events().size());
        assertTrue(restarted.removeClientSession("app", "owner", id));
        assertNull(first.getClientSession("owner", id));
    }

    @Test void cancellationDoesNotCommitAndLateSaveCannotResurrect() {
        var service = new SnapshotSessionService(db);
        String id = service.generateSession("app", "owner");
        service.begin(id);
        Session working = service.getSession("app", "owner", id, Optional.empty()).blockingGet();
        assertThrows(IllegalStateException.class, () -> service.begin(id));
        working.addEvent(com.google.adk.events.Event.builder().id("e").invocationId("i").author("user")
                .content(Content.fromParts(Part.fromText("cancelled"))).build());
        assertTrue(service.getClientSession("owner", id).events().isEmpty());
        service.finish(id, false);
        assertTrue(service.getClientSession("owner", id).events().isEmpty());
        service.begin(id);
        service.getSession("app", "owner", id, Optional.empty()).blockingGet();
        assertTrue(service.removeClientSession("app", "owner", id));
        assertThrows(IllegalStateException.class, () -> service.finish(id, true));
        assertTrue(db.rows.isEmpty());
    }

    @Test void quotaSurvivesRestartAndDeleteReleasesSlot() {
        var service = new SnapshotSessionService(db);
        String first = service.generateSession("app", "owner");
        service.generateSession("app", "owner");
        service.generateSession("app", "owner");
        var restarted = new SnapshotSessionService(db);
        assertThrows(IllegalStateException.class, () -> restarted.generateSession("app", "owner"));
        assertTrue(restarted.removeClientSession("app", "owner", first));
        restarted.generateSession("app", "owner");
        assertEquals(3, restarted.getClientSessionsInfo("app", "owner").size());
    }

    @Test void synchronousFailureReleasesTurn() {
        var service = new SnapshotSessionService(db);
        var tracker = new DropPartialSessionService(service);
        String id = service.generateSession("app", "owner");
        ChatService.withTurnTracking(tracker, id, () -> {
            throw new IllegalArgumentException("failed before streaming");
        }).test().assertError(IllegalArgumentException.class);
        tracker.beginTurn(id);
        tracker.rollbackTurn(id);
    }
}
