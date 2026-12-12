package cn.syo.domain.client.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description 客户端 Agent 能力配置：本地工具、MCP、Skill
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientAgentCapabilitiesEntity {

    /** 启用的服务端本地工具 Provider 名称 */
    private List<String> localTools;

    /** 客户端自定义工具 */
    private List<ClientTool> clientTools;

    /** 客户端配置的 MCP 服务 */
    private List<McpServer> mcpServers;

    /** 客户端启用的 Skill */
    private List<Skill> skills;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClientTool {
        private String id;
        private String name;
        private String description;
        private Boolean enabled;
        private String source;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class McpServer {
        private String id;
        private String name;
        /** sse / stream-http / stdio */
        private String transport;
        private Boolean enabled;
        private String baseUri;
        private String sseEndpoint;
        private String uri;
        private String httpEndpoint;
        private String apiKey;
        private Integer connectTimeout;
        private Integer requestTimeout;
        private String command;
        private List<String> args;
        private Map<String, String> env;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Skill {
        private String name;
        private String description;
        private Boolean enabled;
    }

}
