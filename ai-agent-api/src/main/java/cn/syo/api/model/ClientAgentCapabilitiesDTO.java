package cn.syo.api.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description 客户端 Agent 能力配置（请求/响应共用）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientAgentCapabilitiesDTO {

    private String clientId;

    private List<String> localTools;

    private List<ClientToolDTO> clientTools;

    private List<McpServerDTO> mcpServers;

    private List<SkillDTO> skills;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClientToolDTO {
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
    public static class McpServerDTO {
        private String id;
        private String name;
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
    public static class SkillDTO {
        private String name;
        private String description;
        private Boolean enabled;
    }

}
