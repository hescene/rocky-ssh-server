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
     * sessionId
     */
    String sessionId;
    /** 发起本轮请求时的 SSH 标签页。未选中终端时仍允许纯文本聊天。 */
    String sessionKey;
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
