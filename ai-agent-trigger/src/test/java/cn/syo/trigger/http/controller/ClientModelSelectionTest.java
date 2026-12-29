package cn.syo.trigger.http.controller;

import cn.syo.api.response.Response;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO.AgentModule;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.armory.ArmoryService;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.armory.tree.StrategyHandler;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.service.config.IClientConfigManager;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.domain.common.ModelUrlPolicy;
import cn.syo.domain.user.context.AuthContext;
import cn.syo.types.enums.ResponseCode;
import cn.syo.types.exception.AppException;
import cn.syo.types.exception.ExceptionCause;
import com.google.adk.agents.LlmAgent;
import com.google.adk.runner.InMemoryRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;

import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ClientModelSelectionTest {
    private static final String TARGET = "DYN-app-device-42-agent";
    private final Class<?> originalEnd = DefaultArmoryFactory.endArmoryHandler();
    private final GenericApplicationContext context = new GenericApplicationContext();
    private final ApplicationContextVisitor visitor = new ApplicationContextVisitor();
    private final ClientConfigServiceController controller = new ClientConfigServiceController();
    private ClientAgentConfigEntity config = ClientAgentConfigEntity.builder()
            .baseUrl("https://models.example.org").defaultModel("old").build();
    private int attempts;
    private StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> assemble;

    @BeforeEach
    void setUp() throws Exception {
        AuthContext.set(42L);
        context.refresh();
        inject(visitor, "applicationContext", context);
        inject(controller, "applicationContextVisitor", visitor);
        inject(controller, "aiAgentAutoConfigProperty", template());
        inject(controller, "modelUrlPolicy", ModelUrlPolicy.strict(host ->
                new InetAddress[]{InetAddress.getByName("8.8.8.8")}));
        inject(controller, "clientConfigManager", Proxy.newProxyInstance(IClientConfigManager.class.getClassLoader(),
                new Class<?>[]{IClientConfigManager.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getClientAgentConfig" -> config;
                    case "updateClientAgentDefaultModel" -> {
                        if (config == null) yield false;
                        config.setDefaultModel((String) args[1]);
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                }));
        var service = new ArmoryService();
        inject(service, "defaultArmoryFactory", new DefaultArmoryFactory() {
            @Override
            public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> startArmoryHandler() {
                attempts++;
                return assemble;
            }
        });
        inject(controller, "armoryService", service);
    }

    @AfterEach
    void cleanUp() {
        AuthContext.clear();
        DefaultArmoryFactory.setEndArmoryClass(originalEnd);
        context.close();
    }

    @Test
    void failureDoesNotSelectModelAndSuccessfulRetryCanBeReused() {
        assemble = (command, state) -> { throw new Exception("internal-detail"); };
        assertFailed(select());
        assemble = (command, state) -> {
            var runner = new InMemoryRunner(LlmAgent.builder().name("test_agent").model("test").build(), "app");
            var registration = AiAgentRegisterVO.builder().runner(runner).build();
            visitor.registerBean(TARGET, AiAgentRegisterVO.class, registration);
            return List.of(registration);
        };
        assertEquals(Boolean.TRUE, select().getData());
        assertEquals("new", config.getDefaultModel());
        assertNotNull(context.getBean(TARGET, AiAgentRegisterVO.class).getRunner());
        assertEquals(Boolean.TRUE, select().getData());
        assertEquals(2, attempts);
    }

    @Test
    void switchingModelsReusesSingleRunnerWithoutReassembly() {
        assemble = (command, state) -> {
            assertEquals("DYN-app-device-42", command.getAiAgentConfigTableVO().getAgentApp().getId());
            assertEquals("agent", command.getAiAgentConfigTableVO().getAgentModule().getAgents().get(0).getAgentId());
            var runner = new InMemoryRunner(LlmAgent.builder().name("test_agent").model("test").build(), "app");
            var registration = AiAgentRegisterVO.builder().runner(runner).build();
            visitor.registerBean(TARGET, AiAgentRegisterVO.class, registration);
            return List.of(registration);
        };

        assertEquals(Boolean.TRUE, controller.clientSelectAgentModel("app", "device", "deepseek-chat").getData());
        assertEquals(1, attempts);
        assertEquals("deepseek-chat", config.getDefaultModel());

        // 切换到其他模型时复用同一个单 Runner，不重新触发装配
        assertEquals(Boolean.TRUE, controller.clientSelectAgentModel("app", "device", "deepseek-reasoner").getData());
        assertEquals(Boolean.TRUE, controller.clientSelectAgentModel("app", "device", "deepseek-v4-pro").getData());
        assertEquals(1, attempts);
        assertEquals("deepseek-v4-pro", config.getDefaultModel());

        // 模拟服务商/BaseUrl/ApiKey 变更后旧 Runner 被移除，再次选择时重新装配单 Runner
        visitor.remove(TARGET);
        assertEquals(Boolean.TRUE, controller.clientSelectAgentModel("app", "device", "deepseek-v4-pro").getData());
        assertEquals(2, attempts);
    }

    @Test
    void dynamicSingleRunnerClearsStaticModelSamplingOverridesWithoutMutatingTemplate() {
        var staticTemplate = controllerStaticTemplate();
        var staticModelConfig = new AgentModule.ChatModel.ChatModelConfig();
        staticModelConfig.setTemperature(0.7);
        staticModelConfig.setTopP(0.9);
        staticModelConfig.setMaxTokens(4096);
        staticTemplate.getAgentModule().getModels().get(0).setModelConfig(staticModelConfig);

        assemble = (command, state) -> {
            var dynamicModel = command.getAiAgentConfigTableVO().getAgentModule().getModels().get(0);
            assertEquals("auto", dynamicModel.getModelName());
            assertNull(dynamicModel.getModelConfig(), "动态客户端模型不应继承静态模板的 temperature/topP/maxTokens");
            var runner = new InMemoryRunner(LlmAgent.builder().name("test_agent").model("test").build(), "app");
            var registration = AiAgentRegisterVO.builder().runner(runner).build();
            visitor.registerBean(TARGET, AiAgentRegisterVO.class, registration);
            return List.of(registration);
        };

        config = ClientAgentConfigEntity.builder()
                .baseUrl("https://models.example.org")
                .defaultModel("auto")
                .build();
        assertEquals(Boolean.TRUE, controller.clientSelectAgentModel("app", "device", "auto").getData());
        assertEquals(1, attempts);
        // 静态模板本身的采样配置未被改动
        assertSame(staticModelConfig, staticTemplate.getAgentModule().getModels().get(0).getModelConfig());
        assertEquals(0.7, staticTemplate.getAgentModule().getModels().get(0).getModelConfig().getTemperature());
    }

    @Test
    void missingOrEmptyRunnerCannotPassAsReady() {
        assemble = (command, state) -> List.of();
        assertFailed(select());
        visitor.registerBean(TARGET, AiAgentRegisterVO.class, new AiAgentRegisterVO());
        assertFailed(select());
        assertEquals(2, attempts);
    }

    @Test
    void addressRejectionDuringAssemblyKeepsItsOwnCode() {
        assemble = (command, state) -> { throw new AppException(ExceptionCause.MODEL_URL_NOT_ALLOWED); };
        var response = select();
        assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), response.getCode());
        assertNull(response.getData());
        assertEquals("old", config.getDefaultModel());
    }

    @Test
    void missingConfigurationStillRequestsClientResync() {
        config = null;
        var response = select();
        assertEquals(ResponseCode.SUCCESS.getCode(), response.getCode());
        assertEquals(Boolean.FALSE, response.getData());
        assertEquals(0, attempts);
    }

    private void assertFailed(Response<Boolean> response) {
        assertEquals(ExceptionCause.MODEL_ASSEMBLY_FAILED.code(), response.getCode());
        assertNull(response.getData());
        assertFalse(response.getInfo().isBlank());
        assertFalse(response.getInfo().contains("internal-detail"));
        assertEquals("old", config.getDefaultModel());
    }

    private Response<Boolean> select() {
        return controller.clientSelectAgentModel("app", "device", "new");
    }

    private AiAgentConfigTableVO controllerStaticTemplate() {
        try {
            var field = controller.getClass().getDeclaredField("aiAgentAutoConfigProperty");
            field.setAccessible(true);
            var property = (AiAgentAutoConfigProperty) field.get(controller);
            return property.getTables().get("app");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static AiAgentAutoConfigProperty template() {
        var app = new AiAgentConfigTableVO.AgentApp();
        app.setId("app");
        app.setName("app");
        var agent = new AgentModule.Agent();
        agent.setAgentId("agent");
        agent.setAgentName("agent");
        var module = new AgentModule();
        module.setAiApi(new AgentModule.AiApi());
        module.setModels(List.of(new AgentModule.ChatModel()));
        module.setAgents(List.of(agent));
        var table = new AiAgentConfigTableVO();
        table.setAgentApp(app);
        table.setAgentModule(module);
        var properties = new AiAgentAutoConfigProperty();
        properties.setTables(Map.of("app", table));
        return properties;
    }

    private static void inject(Object target, String field, Object value) throws ReflectiveOperationException {
        var declared = target.getClass().getDeclaredField(field);
        declared.setAccessible(true);
        declared.set(target, value);
    }
}
