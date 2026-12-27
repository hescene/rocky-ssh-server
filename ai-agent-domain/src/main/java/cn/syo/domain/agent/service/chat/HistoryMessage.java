package cn.syo.domain.agent.service.chat;

import com.google.adk.agents.Role;
import com.google.adk.events.Event;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import java.util.Optional;

/** 入库和返回给桌面端共用同一个可见性规则，避免工具数据被重建为普通文本。 */
public record HistoryMessage(String role, String text) {
    public static Optional<HistoryMessage> from(Event event) {
        if (event == null || event.partial().orElse(false) || !event.functionResponses().isEmpty()) {
            return Optional.empty();
        }
        return event.content().flatMap(content -> {
            String role = historyRole(event, content);
            if (role == null) return Optional.empty();
            String text = visibleText(content);
            return text.isBlank() ? Optional.empty() : Optional.of(new HistoryMessage(role, text));
        });
    }

    private static String historyRole(Event event, Content content) {
        String author = event.author();
        if ("system".equalsIgnoreCase(author)) {
            return null;
        }

        String contentRole = content.role().orElse("");
        if (Role.USER.equals(contentRole)) {
            // ADK 也会用 user role 承载工具响应或代理间输入，不能把它们当作终端用户消息。
            if (!event.functionCalls().isEmpty()) {
                return null;
            }
            if (author == null || author.isBlank() || Role.USER.equals(author)) {
                return "user";
            }
            return null;
        }
        if (Role.MODEL.equals(contentRole) || "assistant".equals(contentRole)) {
            return "assistant";
        }
        if (!contentRole.isEmpty()) {
            // system prompt 以及其他内部 role 不返回给客户端。
            return null;
        }

        // 兼容未显式设置 content role 的 ADK 事件，按其 author 判断来源。
        if (Role.USER.equals(author)) {
            return event.functionCalls().isEmpty() ? "user" : null;
        }
        if (author == null || author.isBlank()) {
            return null;
        }
        return "assistant";
    }

    private static String visibleText(Content content) {
        StringBuilder text = new StringBuilder();
        content.parts().ifPresent(parts -> {
            for (Part part : parts) {
                if (part == null || Boolean.TRUE.equals(part.thought().orElse(false))) {
                    continue;
                }
                if (part.functionCall().isPresent() || part.functionResponse().isPresent()) {
                    continue;
                }
                part.text().ifPresent(text::append);
            }
        });
        return text.toString();
    }
}
