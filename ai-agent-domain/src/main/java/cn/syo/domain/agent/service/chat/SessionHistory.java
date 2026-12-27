package cn.syo.domain.agent.service.chat;

import cn.syo.domain.agent.repository.SessionSnapshotStore.Meta;
import com.google.adk.JsonBaseModel;
import com.google.adk.events.Event;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** 仅保留可见对话，不把工具参数、终端输出、思考片段或上一轮授权写回新进程。 */
record SessionHistory(int format, long updated, List<Message> messages) {
    record Message(String id, String invocation, String author, long timestamp, String text) {}

    static String encode(Session session) {
        List<Message> messages = new ArrayList<>();
        for (Event event : session.events()) {
            HistoryMessage.from(event).ifPresent(message -> {
                String author = "user".equals(message.role()) ? "user" : event.author();
                messages.add(new Message(event.id(), event.invocationId(), author, event.timestamp(), message.text()));
            });
        }
        return JsonBaseModel.toJsonString(new SessionHistory(1, session.lastUpdateTime().toEpochMilli(), messages));
    }

    static Session decode(Meta key, String json) {
        SessionHistory history;
        try {
            history = JsonBaseModel.getMapper().readValue(json, SessionHistory.class);
        } catch (IOException e) {
            throw new IllegalStateException("无法读取会话历史");
        }
        if (history.format != 1) throw new IllegalStateException("未知会话历史版本");
        Session session = Session.builder(key.sessionId()).appName(key.appId()).userId(key.clientId())
                .lastUpdateTime(Instant.ofEpochMilli(history.updated)).build();
        for (Message message : history.messages) {
            Content content = Content.builder().role("user".equals(message.author) ? "user" : "model")
                    .parts(List.of(Part.fromText(message.text))).build();
            session.addEvent(Event.builder().id(message.id).author(message.author)
                    .invocationId(message.invocation).timestamp(message.timestamp).content(content).build());
        }
        return session;
    }
}
