package cn.syo.domain.agent.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author syo
 * @description 自动装配VO值对象
 * @date 2026-10-16 18:16
 */
@Data
public class AiAgentConfigTableVO {
    // 主智能体
    private AgentApp agentApp;

    // 智能体编排模块
    private AgentModule agentModule;

    @Data
    public static class AgentApp {
        // 智能体app名称
        private String name;

        // 智能体appId
        private String id;

        // 智能体app描述
        private String desc;

        // 内部框架类型
        private String frameType = "SpringAi";
    }

    @Data
    public static class AgentModule {
        // LLM访问Api信息
        private AiApi aiApi;

        // LLM模型配置
        private List<ChatModel> models;

        // Agent列表
        private List<Agent> agents;

        // Mcp 工具服务
        private ToolMcp toolMcp;

        // 技能Skill装配
        private List<Skill> skills;

        // Agent工作流
        private List<AgentWorkflow> agentWorkflows;

        // Runner配置
        private RunnerConfig runnerConfig;

        @Data
        public static class AiApi {
            // LLM BaseUrl
            private String baseUrl;

            // LLM ApiKey
            private String apiKey;

            // LLM chat endpoint
            private String completionsPath = "/v1/chat/completions";

            // LLM embedding path
            private String embeddingsPath = "/v1/embeddings";
        }

        @Data
        public static class ChatModel {
            // LLM 模型Id
            private String modelId;

            // LLM 模型名称
            private String modelName;

            // LLM 模型配置
            private ChatModelConfig modelConfig;

            @Data
            public static class ChatModelConfig {
                private Double temperature = 0.7;          // 0~2，null = 用服务端默认
                private Double topP;                 // 0~1，核采样
                private Integer maxTokens;           // 与 maxCompletionTokens 二选一
                private Integer maxCompletionTokens;
                private List<String> stop;           // 停止词
                private Double frequencyPenalty;     // -2~2，按出现次数惩罚
                private Double presencePenalty;      // -2~2，按是否出现惩罚
                private Integer seed;                // 固定随机性，便于复现
                private Integer n;                   // 生成几个候选（>1 时结果要按 index 0 取）
                private Boolean logprobs;
                private Integer topLogprobs;         // 必须先开 logprobs
                private Map<String, Integer> logitBias = new LinkedHashMap<>();  // -100~100，调整 token 概率
            }
        }

        @Data
        public static class ToolMcp {

            private List<SSEServerParameters> sse;

            private List<StdioServerParameters> stdio;

            private List<StreamHttpSeverParameters> streamHttp;

            private List<LocalServerParameters> local;

            @Data
            public static class SSEServerParameters {
                private String name;
                private String baseUri;
                private String sseEndpoint;
                private Integer requestTimeout = 3000;

            }

            @Data
            public static class StdioServerParameters {
                private String name;
                private Integer requestTimeout = 3000;
                private ServerParameters serverParameters;

                @Data
                public static class ServerParameters {
                    private String command;
                    private List<String> args;
                    private Map<String, String> env;
                }
            }

            @Data
            public static class StreamHttpSeverParameters {
                private String name;
                private String uri;
                private String httpEndpoint;
                private String apiKey;
                private Integer connectTimeout;
                private Integer requestTimeout;
            }

            @Data
            public static class LocalServerParameters {
                private String name;
            }
        }

        @Data
        public static class Skill {
            // dir（本机绝对路径） 和 resource（类路径）
            private String type = "dir";
            private String path;
        }

        @Data
        public static class Agent {
            // agent的Id用于标识唯一的agent
            private String agentId;

            // agent的名称
            private String agentName;

            // agent使用的model及其配置
            private String agentModelId;

            // 指令
            private String instruction;

            // 描述
            private String desc;

            // 输出key
            private String outputKey;
        }

        @Data
        public static class AgentWorkflow{
            // agent的名称
            private String agentWorkflowName;

            // agent的Id用于标识唯一的agent
            private String agentId;

            // 描述
            private String desc;

            // 类型；loop、parallel、sequential
            private String type;

            // 一个Agent工作流本身也是以一个Agent，因此子agent也可能是一个工作流
            private List<String> subAgents;

            // 最大迭代
            private Integer maxIterations = 3;
        }

        @Data
        public static class RunnerConfig {
            // Runner节点组装策略
            private String armoryStrategy = "main";

            // 主要组装节点
            private String main;

            // 插件
            List<String> plugins;
        }
    }
}

