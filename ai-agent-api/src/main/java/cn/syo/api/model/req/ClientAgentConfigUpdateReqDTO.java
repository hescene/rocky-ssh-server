package cn.syo.api.model.req;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 客户端Agent配置更新请求
 * @date 2026-10-29 09:00
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientAgentConfigUpdateReqDTO {
    /**
     * clientId用于唯一标识一个客户端
     */
    private String clientId;
    /**
     * llm提供商
     */
    private String provider;
    /**
     * baseUrl
     */
    private String baseUrl;
    /**
     * apiKey
     */
    private String apiKey;
    /**
     * 聊天端点
     */
    private String completionsPath;
    /**
     * embedding端点
     */
    private String embeddingsPath;
    /**
     * 默认模型
     */
    private String defaultModel;
}
