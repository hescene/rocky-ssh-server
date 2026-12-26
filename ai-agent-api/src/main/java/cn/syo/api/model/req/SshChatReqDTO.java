package cn.syo.api.model.req;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

/**
 * @author syo
 * @description SSH 聊天请求DTO
 * @date 2026-11-03 22:18
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SshChatReqDTO {
    /**
     * appId
     */
    String appId;

    /**
     * agentId
     */
    String agentId;

    /**
     * clientId
     */
    String clientId;

    /**
     * sessionId（指的是Agent的会话）
     */
    String sessionId;

    /**
     * sessionKey（指的是SSH会话）
     */
    String sessionKey;
    /** 客户端为每次请求生成，回传以核对本地审批策略。 */
    String turnId;

    /**
     * modelId
     */
    String modelId;

    /**
     * 是否流式请求
     */
    Boolean stream;

    /**
     * 文本内容
     */
    List<String> texts;

    /**
     * 文件内容
     */
    List<UserChatReqDTO.File> files;

    /**
     * 工作目录，绝对路径；为空时使用默认目录
     */
    String workDir;
}
