package cn.syo.domain.agent.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * @author syo
 * @description 和AI对话需要传递的命令参数
 * @date 2026-10-22 15:46
 */
@Slf4j
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ChatCommandEntity {

    // agent app id 用于指定哪个app
    private String agentAppId;

    // agent id 用于指定运行哪个agent或agent work flow
    private String agentId;

    // session id 用于指定运行在哪个session中
    private String sessionId;

    // user id
    private String userId;

    // 工作目录，绝对路径；为空时使用默认目录
    private String workDir;

    // 对话的文本内容
    private List<Content.Text> textList;

    // 对话的文件
    private List<Content.File> fileList;

    // 对话的文件二进制
    private List<Content.InlineData> inlineDataList;

    @Data
    public static class Content {

        @Data
        @AllArgsConstructor
        @NoArgsConstructor
        public static class Text {
            private String message;
        }

        @Data
        @AllArgsConstructor
        @NoArgsConstructor
        public static class File {
            private String fileUri;
            private String mimeType;
        }

        @Data
        @AllArgsConstructor
        @NoArgsConstructor
        public static class InlineData {
            private byte[] bytes;
            private String mimeType;
        }
    }

    /**
     * 构建纯文本聊天命令
     * @param agentAppId app id
     * @param agentId agent id
     * @param sessionId session id
     * @param messages 用户消息
     * @return ChatCommandEntity实体
     */
    public ChatCommandEntity buildTextMessagesCommand(String agentAppId, String agentId, String userId, String sessionId, List<String> messages) {
        return ChatCommandEntity.builder()
                .agentAppId(agentAppId)
                .agentId(agentId)
                .sessionId(sessionId)
                .userId(userId)
                .textList(messages.stream().map(Content.Text::new).toList())
                .build();
    }
}
