package cn.syo.domain.agent.service.chat;

import cn.syo.domain.agent.adapter.SshChatServiceAdapter;
import cn.syo.domain.agent.model.entity.ChatCommandEntity;
import cn.syo.domain.agent.model.entity.SshChatCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.repository.IClientAgentConfigRepository;
import cn.syo.domain.agent.repository.IClientSessionsRepository;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.armory.matter.patch.MySpringAI;
import cn.syo.domain.agent.service.workspace.WorkspaceBeforeModelCallback;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import cn.syo.domain.client.model.dto.ClientAgentConfigDTO;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.model.entity.ClientAgentModelConfigEntity;
import cn.syo.domain.client.service.config.impl.ClientConfigManager;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.domain.common.ModelUrlPolicy;
import com.google.adk.agents.LlmAgent;
import com.google.adk.artifacts.InMemoryArtifactService;
import com.google.adk.memory.InMemoryMemoryService;
import com.google.adk.runner.Runner;
import com.google.adk.sessions.InMemorySessionService;
import com.google.adk.sessions.Session;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import reactor.core.publisher.Flux;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SingleRunnerModelSwitchTest {

    @Test
    void singleRunnerRoutesPerTurnModelWithoutRebuildingOrCrossSessionLeak() throws Exception {
        List<String> requestedModels = new CopyOnWriteArrayList<>();
        OpenAiChatOptions defaultOptions = OpenAiChatOptions.builder()
                .baseUrl("https://api.deepseek.com")
                .apiKey("sk-test")
                .model("deepseek-v4-pro")
                .build();

        ChatModel recordingModel = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                OpenAiChatOptions options = (OpenAiChatOptions) prompt.getOptions();
                String model = options.getModel();
                // 默认未配置采样参数时，不应注入 temperature/topP/maxTokens，确保兼容 auto 与推理模型
                assertNull(options.getTemperature());
                assertNull(options.getTopP());
                assertNull(options.getMaxTokens());
                requestedModels.add(model);
                return Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("reply:" + model)))));
            }

            @Override
            public ChatOptions getOptions() {
                return defaultOptions;
            }
        };

        WorkspaceRegistry workspaceRegistry = new WorkspaceRegistry();
        InMemorySessionService sessionService = new InMemorySessionService();
        LlmAgent agent = LlmAgent.builder()
                .model(new MySpringAI(recordingModel))
                .name("RockySSHAgent")
                .description("test")
                .instruction("be concise")
                .beforeModelCallback(new WorkspaceBeforeModelCallback(workspaceRegistry))
                .build();
        Runner singleRunner = new Runner(
                agent,
                "RockySSHAgent-RockySSHAgent",
                new InMemoryArtifactService(),
                new DropPartialSessionService(sessionService),
                new InMemoryMemoryService(),
                List.of());

        String runnerKey = "DYN-RockySSHAgent-dev-42-RockySSHAgent";
        AiAgentRegisterVO registerVO = AiAgentRegisterVO.builder()
                .appName("RockySSHAgent-RockySSHAgent")
                .agentId(runnerKey)
                .agentName("RockySSHAgent")
                .runner(singleRunner)
                .build();

        DefaultArmoryFactory armoryFactory = new DefaultArmoryFactory() {
            @Override
            public AiAgentRegisterVO getRegisteredAiAgent(String beanName) {
                return runnerKey.equals(beanName) ? registerVO : null;
            }
        };

        Session s1 = sessionService.createSession("RockySSHAgent-RockySSHAgent", "dev-42").blockingGet();
        Session s2 = sessionService.createSession("RockySSHAgent-RockySSHAgent", "dev-42").blockingGet();

        IClientSessionsRepository sessionsRepo = new IClientSessionsRepository() {
            @Override
            public List<Session> getClientSessionsInfo(String appId, String clientId) {
                return List.of(s1, s2);
            }

            @Override
            public Session getClientSession(String clientId, String sessionId) {
                if (s1.id().equals(sessionId)) return s1;
                if (s2.id().equals(sessionId)) return s2;
                return null;
            }

            @Override
            public String generateSession(String appId, String clientId) {
                return s1.id();
            }

            @Override
            public boolean removeClientSession(String appId, String clientId, String sessionId) {
                return true;
            }
        };

        ChatService chatService = new ChatService();
        setField(chatService, "defaultArmoryFactory", armoryFactory);
        setField(chatService, "workspaceRegistry", workspaceRegistry);
        setField(chatService, "clientSessionsRepository", sessionsRepo);

        SshChatServiceAdapter adapter = new SshChatServiceAdapter();
        setField(adapter, "chatService", chatService);

        // 会话 1 第一轮选 deepseek-chat
        runTurn(adapter, s1.id(), "deepseek-chat", "turn-1", "hi");
        // 同一会话切模型为 deepseek-reasoner，仍命中同一个单 Runner
        runTurn(adapter, s1.id(), "deepseek-reasoner", "turn-2", "think");
        // 会话 2 未显式传模型，沿用单 Runner 默认模型 deepseek-v4-pro，不受会话 1 影响
        runTurn(adapter, s2.id(), "", "turn-3", "default");
        // 会话 1 再切回 auto（不支持 temperature 的路由模型）
        runTurn(adapter, s1.id(), "auto", "turn-4", "back");

        assertEquals(List.of("deepseek-chat", "deepseek-reasoner", "deepseek-v4-pro", "auto"), requestedModels);
    }

    @Test
    void configManagerRebuildsRunnerOnlyWhenProviderBaseUrlApiKeyOrCompletionsPathChanges() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/v1/models", exchange -> {
            byte[] body = "{\"data\":[{\"id\":\"deepseek-v4-pro\"},{\"id\":\"deepseek-chat\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/alt/v1/models", exchange -> {
            byte[] body = "{\"data\":[{\"id\":\"deepseek-v4-pro\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            AtomicReference<ClientAgentConfigEntity> saved = new AtomicReference<>();
            IClientAgentConfigRepository repo = new IClientAgentConfigRepository() {
                @Override
                public void updateClientAgentConfig(ClientAgentConfigEntity entity) {
                    saved.set(entity);
                }

                @Override
                public ClientAgentConfigEntity getClientAgentConfig(String clientId) {
                    return saved.get();
                }

                @Override
                public ClientAgentModelConfigEntity getClientAgentModelConfig(String clientId) {
                    return null;
                }

                @Override
                public boolean updateClientAgentModelConfig(String clientId, String selectedModel) {
                    return true;
                }
            };

            List<String> removedBeans = new ArrayList<>();
            ApplicationContextVisitor visitor = new ApplicationContextVisitor() {
                @Override
                public boolean remove(String beanName) {
                    removedBeans.add(beanName);
                    return true;
                }
            };

            AiAgentAutoConfigProperty prop = new AiAgentAutoConfigProperty();
            AiAgentConfigTableVO table = new AiAgentConfigTableVO();
            AiAgentConfigTableVO.AgentApp app = new AiAgentConfigTableVO.AgentApp();
            app.setId("RockySSHAgent");
            table.setAgentApp(app);
            AiAgentConfigTableVO.AgentModule module = new AiAgentConfigTableVO.AgentModule();
            AiAgentConfigTableVO.AgentModule.Agent agent = new AiAgentConfigTableVO.AgentModule.Agent();
            agent.setAgentId("RockySSHAgent");
            module.setAgents(List.of(agent));
            table.setAgentModule(module);
            prop.setTables(Map.of("RockySSHAgent", table));

            ClientConfigManager manager = new ClientConfigManager();
            setField(manager, "clientAgentConfigRepository", repo);
            setField(manager, "aiAgentAutoConfigProperty", prop);
            setField(manager, "applicationContextVisitor", visitor);
            setField(manager, "modelUrlPolicy", ModelUrlPolicy.allowingPrivateAddresses());

            String baseUrl = "http://127.0.0.1:" + port;
            String expectedRunnerBean = "DYN-RockySSHAgent-dev-42-RockySSHAgent";

            // 1. 首次保存：需要重建（清理旧 Runner）
            manager.updateClientAgentConfig(ClientAgentConfigDTO.builder()
                    .clientId("dev-42").provider("OpenAi").baseUrl(baseUrl)
                    .apiKey("sk-1").completionsPath("").defaultModel("deepseek-v4-pro").build());
            assertTrue(removedBeans.contains(expectedRunnerBean));

            // 2. 仅更改默认模型（服务商、BaseUrl、ApiKey、CompletionsPath 均未变）：不重建 Runner
            removedBeans.clear();
            manager.updateClientAgentConfig(ClientAgentConfigDTO.builder()
                    .clientId("dev-42").provider("OpenAi").baseUrl(baseUrl)
                    .apiKey("sk-1").completionsPath("").defaultModel("deepseek-chat").build());
            assertFalse(removedBeans.contains(expectedRunnerBean));

            // 3. 修改 API Key：触发重建 Runner
            removedBeans.clear();
            manager.updateClientAgentConfig(ClientAgentConfigDTO.builder()
                    .clientId("dev-42").provider("OpenAi").baseUrl(baseUrl)
                    .apiKey("sk-2").completionsPath("").defaultModel("deepseek-chat").build());
            assertTrue(removedBeans.contains(expectedRunnerBean));

            // 4. 修改 BaseUrl：触发重建 Runner
            removedBeans.clear();
            manager.updateClientAgentConfig(ClientAgentConfigDTO.builder()
                    .clientId("dev-42").provider("OpenAi").baseUrl(baseUrl + "/alt")
                    .apiKey("sk-2").completionsPath("").defaultModel("deepseek-v4-pro").build());
            assertTrue(removedBeans.contains(expectedRunnerBean));

            // 5. 修改服务商：触发重建 Runner
            removedBeans.clear();
            manager.updateClientAgentConfig(ClientAgentConfigDTO.builder()
                    .clientId("dev-42").provider("Anthropic").baseUrl(baseUrl + "/alt")
                    .apiKey("sk-2").completionsPath("").defaultModel("deepseek-v4-pro").build());
            assertTrue(removedBeans.contains(expectedRunnerBean));
        } finally {
            server.stop(0);
        }
    }

    private static void runTurn(SshChatServiceAdapter adapter, String sessionId, String modelId, String turnId, String text) {
        SshChatCommandEntity cmd = SshChatCommandEntity.builder()
                .agentAppId("RockySSHAgent")
                .agentId("RockySSHAgent")
                .clientId("dev-42")
                .modelId(modelId)
                .sessionId(sessionId)
                .sessionKey("tab-1")
                .turnId(turnId)
                .textList(List.of(new ChatCommandEntity.Content.Text(text)))
                .fileList(List.of())
                .inlineDataList(List.of())
                .build();
        adapter.streamChatWithSpecificSession(cmd).getEvent().toList().blockingGet();
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
