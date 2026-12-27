package cn.syo.domain.agent.service.chat;

import cn.syo.domain.agent.repository.IClientSessionsRepository;
import cn.syo.domain.agent.repository.SessionSnapshotStore;
import cn.syo.domain.agent.repository.SessionSnapshotStore.Meta;
import com.google.adk.events.Event;
import com.google.adk.sessions.*;
import io.reactivex.rxjava3.core.*;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** 每轮使用独立的可变副本。查询接口只读取已经提交的版本。 */
public final class SnapshotSessionService implements BaseSessionService, IClientSessionsRepository {
    private final SessionSnapshotStore store;
    private final ConcurrentMap<String, Turn> active = new ConcurrentHashMap<>();
    private static final class Turn {
        Meta key;
        Session session;
    }

    public SnapshotSessionService(SessionSnapshotStore store) {
        this.store = store;
    }

    void begin(String id) {
        if (active.putIfAbsent(id, new Turn()) != null) throw new IllegalStateException("该会话正在生成回复");
    }

    void finish(String id, boolean commit) {
        Turn turn = active.get(id);
        if (turn == null) return;
        try {
            synchronized (turn) {
                if (commit && turn.session != null) {
                    store.save(turn.key, SessionHistory.encode(turn.session));
                }
            }
        } finally {
            active.remove(id, turn);
        }
    }

    private Optional<Meta> find(String owner, String id) {
        return store.list(owner).stream().filter(m -> m.sessionId().equals(id)).findFirst();
    }

    private Session read(Meta meta) {
        return SessionHistory.decode(meta, store.load(meta)
                .orElseThrow(() -> new IllegalStateException("会话已更新或已删除，请刷新")));
    }

    @Override public String generateSession(String appId, String clientId) {
        return createSession(appId, clientId).blockingGet().id();
    }

    @Override public List<Session> getClientSessionsInfo(String appId, String clientId) {
        return store.list(clientId).stream().filter(m -> appId.equals(m.appId())).map(this::read)
                .sorted(Comparator.comparing((Session s) -> s.lastUpdateTime()).reversed()).toList();
    }

    @Override public Session getClientSession(String clientId, String id) {
        return find(clientId, id).map(this::read).orElse(null);
    }

    @Override public boolean removeClientSession(String appId, String clientId, String id) {
        return find(clientId, id).filter(m -> appId.equals(m.appId())).map(store::delete).orElse(false);
    }

    @Override public Single<Session> createSession(String app, String owner,
                                                   ConcurrentMap<String, Object> state, String id) {
        return Single.fromCallable(() -> {
            String key = id == null || id.isBlank() ? UUID.randomUUID().toString() : id;
            Session session = Session.builder(key).appName(app).userId(owner)
                    .state(state == null ? Map.of() : state).lastUpdateTime(Instant.now()).build();
            // 同一进程内串行分配名额，防止并发首次发送绕过三会话限制。
            synchronized (this) {
                if (active.containsKey(key)) throw new IllegalStateException("会话已删除");
                if (store.list(owner).size() >= 3) throw new IllegalStateException("每个客户端最多创建三个会话");
                store.save(new Meta(app, owner, key, 0), SessionHistory.encode(session));
            }
            return session;
        });
    }

    @Override public Maybe<Session> getSession(String app, String owner, String id, Optional<GetSessionConfig> config) {
        return Maybe.fromCallable(() -> {
            Turn turn = active.get(id);
            if (turn != null && config.isEmpty()) {
                synchronized (turn) {
                    if (turn.session == null) {
                        turn.key = find(owner, id).filter(m -> app.equals(m.appId()))
                                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
                        turn.session = read(turn.key);
                    }
                    return owner.equals(turn.key.clientId()) && app.equals(turn.key.appId()) ? turn.session : null;
                }
            }
            Session session = find(owner, id).filter(m -> app.equals(m.appId())).map(this::read).orElse(null);
            if (session != null && config.isPresent()) {
                List<Event> events = session.events();
                config.get().numRecentEvents().ifPresent(n -> events.subList(0, Math.max(0, events.size() - n)).clear());
                config.get().afterTimestamp().ifPresent(t -> events.removeIf(e -> Instant.ofEpochMilli(e.timestamp()).isBefore(t)));
            }
            return session;
        });
    }

    @Override public Single<Event> appendEvent(Session session, Event event) {
        Turn turn = active.get(session.id());
        if (turn == null) return Single.error(new IllegalStateException("会话轮次已结束"));
        synchronized (turn) {
            if (turn.session != session) return Single.error(new IllegalStateException("会话轮次已变更"));
            session.lastUpdateTime(Instant.ofEpochMilli(event.timestamp()));
            return BaseSessionService.super.appendEvent(session, event);
        }
    }

    @Override public Completable deleteSession(String app, String owner, String id) {
        return Completable.fromAction(() -> find(owner, id).filter(m -> app.equals(m.appId())).ifPresent(store::delete));
    }

    @Override public Single<ListSessionsResponse> listSessions(String app, String owner) {
        return Single.fromCallable(() -> ListSessionsResponse.builder().sessions(getClientSessionsInfo(app, owner)).build());
    }

    @Override public Single<ListEventsResponse> listEvents(String app, String owner, String id) {
        return getSession(app, owner, id, Optional.empty())
                .map(s -> ListEventsResponse.builder().events(s.immutableEvents()).build())
                .defaultIfEmpty(ListEventsResponse.builder().build());
    }
}
