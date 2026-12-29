package cn.syo.trigger.http.controller;

import cn.syo.api.model.req.ClientAgentConfigUpdateReqDTO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.repository.IClientAgentConfigRepository;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.service.config.impl.ClientConfigManager;
import cn.syo.domain.common.ModelUrlPolicy;
import cn.syo.domain.user.context.AuthContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 从接口入参到配置存储，两个接口路径各自保存。 */
class ClientAgentConfigPathsTest {

    private final ClientConfigServiceController controller = new ClientConfigServiceController();
    private final ClientConfigManager manager = new ClientConfigManager();
    private ClientAgentConfigEntity saved;

    @BeforeEach
    void setUp() throws Exception {
        AuthContext.set(42L);
        var properties = new AiAgentAutoConfigProperty();
        properties.setTables(Map.of());
        inject(manager, "aiAgentAutoConfigProperty", properties);
        inject(manager, "modelUrlPolicy", ModelUrlPolicy.strict(host ->
                new InetAddress[]{InetAddress.getByName("8.8.8.8")}));
        inject(manager, "clientAgentConfigRepository", Proxy.newProxyInstance(
                IClientAgentConfigRepository.class.getClassLoader(),
                new Class<?>[]{IClientAgentConfigRepository.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getClientAgentConfig" -> saved;
                    case "updateClientAgentConfig" -> {
                        saved = (ClientAgentConfigEntity) args[0];
                        yield method.getReturnType() == boolean.class ? true : null;
                    }
                    default -> throw new AssertionError(method);
                }));
        inject(controller, "clientConfigManager", manager);
    }

    @AfterEach
    void cleanUp() {
        AuthContext.clear();
    }

    @Test
    void savesCompletionsAndEmbeddingsPathsSeparately() {
        update("/custom/chat", "/custom/embeddings");

        ClientAgentConfigEntity config = manager.getClientAgentConfig(saved.getClientId());
        assertEquals("/custom/chat", config.getCompletionsPath());
        assertEquals("/custom/embeddings", config.getEmbeddingsPath());
    }

    @Test
    void doesNotFillMissingEmbeddingsPathFromCompletionsPath() {
        update("/custom/chat", null);

        assertEquals("/custom/chat", saved.getCompletionsPath());
        assertNull(saved.getEmbeddingsPath());
    }

    private void update(String completionsPath, String embeddingsPath) {
        // 未知服务商不会请求模型列表，测试不访问网络
        var response = controller.updateClientAgentConfig(ClientAgentConfigUpdateReqDTO.builder()
                .clientId("device").provider("none").baseUrl("https://models.example.org").apiKey("test")
                .completionsPath(completionsPath).embeddingsPath(embeddingsPath).defaultModel("model").build());
        assertEquals("0000", response.getCode());
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
