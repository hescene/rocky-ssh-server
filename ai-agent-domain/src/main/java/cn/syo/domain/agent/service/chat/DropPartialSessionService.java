package cn.syo.domain.agent.service.chat;

import com.google.adk.events.Event;
import com.google.adk.sessions.BaseSessionService;
import com.google.adk.sessions.GetSessionConfig;
import com.google.adk.sessions.ListEventsResponse;
import com.google.adk.sessions.ListSessionsResponse;
import com.google.adk.sessions.Session;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * @author syo
 * @description 会话服务装饰器：流式片段（partial=true）只透传给 SSE，不写会话历史；
 * 最终响应由 {@code MySpringAI} 聚合后以 partial=false 发出，正常落库，
 * 这样 outputKey 等 stateDelta 能在工作流下一跳之前生效。
 * 同时支持按轮次回滚：模型报错时把本轮写入的事件从真实会话里截断。
 * @date 2026-10-24
 */
@Slf4j
public class DropPartialSessionService implements BaseSessionService {

    // 被代理的SessionService
    private final BaseSessionService delegate;

    /** 进行中的轮次：sessionId -> 本轮起始的事件位置 */
    private final ConcurrentMap<String, TurnState> turns = new ConcurrentHashMap<>();

    public DropPartialSessionService(BaseSessionService delegate) {
        this.delegate = delegate;
    }

    /** 一轮开始前调用 */
    public void beginTurn(String sessionId) {
        if (delegate instanceof SnapshotSessionService snapshots) snapshots.begin(sessionId);
        turns.put(sessionId, new TurnState());
    }

    /** 一轮正常结束时调用 */
    public void endTurn(String sessionId) {
        if (turns.remove(sessionId) != null && delegate instanceof SnapshotSessionService snapshots) {
            snapshots.finish(sessionId, true);
        }
    }

    /** 一轮失败或被取消时调用：把真实会话截断回本轮开始前的状态 */
    public void rollbackTurn(String sessionId) {
        TurnState state = turns.remove(sessionId);
        if (state == null) {
            return;
        }
        if (delegate instanceof SnapshotSessionService snapshots) {
            snapshots.finish(sessionId, false);
            return;
        }
        synchronized (state) {
            state.rolledBack = true;
            if (state.session == null || state.baseline < 0) {
                return;
            }
            try {
                List<Event> events = state.session.events();
                if (events.size() > state.baseline) {
                    int removed = events.size() - state.baseline;
                    events.subList(state.baseline, events.size()).clear();
                    log.warn("♻️ 已回滚未完成轮次: session={}, 移除事件数={}", sessionId, removed);
                }
            } catch (Exception e) {
                log.warn("⚠️ 回滚未完成轮次异常: {}", e.getMessage());
            }
        }
    }

    @Override
    public Single<Event> appendEvent(Session session, Event event) {
        if (event.partial().orElse(false)) {
            return Single.just(event);
        }
        // 记录本轮写入的真实 Session 对象和起始位置（ADK 会把传入的 session 存回服务）
        TurnState state = turns.get(session.id());
        if (state != null) {
            synchronized (state) {
                if (state.rolledBack) {
                    return Single.just(event);
                }
                state.session = session;
                if (state.baseline < 0) {
                    state.baseline = session.events().size();
                }
                return delegate.appendEvent(session, event);
            }
        }
        return delegate.appendEvent(session, event);
    }

    private static final class TurnState {
        private Session session;
        private int baseline = -1;
        private boolean rolledBack;
    }

    @Override
    public Single<Session> createSession(String appName, String userId,
                                         ConcurrentMap<String, Object> state, String sessionId) {
        return delegate.createSession(appName, userId, state, sessionId);
    }

    @Override
    public Maybe<Session> getSession(String appName, String userId, String sessionId,
                                     Optional<GetSessionConfig> config) {
        return delegate.getSession(appName, userId, sessionId, config);
    }

    @Override
    public Single<ListSessionsResponse> listSessions(String appName, String userId) {
        return delegate.listSessions(appName, userId);
    }

    @Override
    public Completable deleteSession(String appName, String userId, String sessionId) {
        return delegate.deleteSession(appName, userId, sessionId);
    }

    @Override
    public Single<ListEventsResponse> listEvents(String appName, String userId, String sessionId) {
        return delegate.listEvents(appName, userId, sessionId);
    }
}
