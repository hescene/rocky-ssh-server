package cn.syo.domain.client.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 客户端Agent配置实体
 * @date 2026-11-03 23:05
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientAgentConfigEntity {
    /**
     * 客户端Id
     */
    private String clientId;
    /**
     * 提供商（API标准）
     */
    private String provider;
    /**
     * 访问端点BaseUrl
     */
    private String baseUrl;
    /**
     * 访问端点
     */
    private String apiKey;
    /**
     * 默认模型（当前使用的模型）
     */
    private String defaultModel;
    /**
     * 可使用的模型列表
     */
    private String models;
    /**
     * chat访问端点
     */
    private String completionsPath;
    /**
     * embedding访问端点
     */
    private String embeddingsPath;
    /**
     * 客户端能力配置：本地工具、MCP、Skill
     */
    private ClientAgentCapabilitiesEntity capabilities;
}
