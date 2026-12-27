package cn.syo.trigger.http.controller;

import cn.syo.api.model.resp.SessionInfoRespVO;
import cn.syo.domain.agent.service.chat.HistoryMessage;
import com.google.adk.sessions.Session;
import java.util.List;
import java.util.Optional;

final class SessionHistoryView {
    private SessionHistoryView() {}

    static List<SessionInfoRespVO.Message> from(Session session) {
        if (session == null) return List.of();
        return session.events().stream().map(HistoryMessage::from).flatMap(Optional::stream)
                .map(m -> new SessionInfoRespVO.Message(m.role(), m.text())).toList();
    }
}
