package cn.syo.domain.common;

import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.repository.IClientAgentConfigRepository;
import cn.syo.domain.client.model.dto.ClientAgentConfigDTO;
import cn.syo.domain.client.model.dto.ClientAgentModelsDTO;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.model.entity.ClientAgentModelConfigEntity;
import cn.syo.domain.client.service.config.impl.ClientConfigManager;
import cn.syo.types.exception.AppException;
import cn.syo.types.exception.ExceptionCause;
import com.openai.core.RequestOptions;
import com.openai.core.http.HttpMethod;
import com.openai.core.http.HttpRequest;
import com.openai.core.http.HttpResponse;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModelListClientAndConfigSecurityTest {

    private HttpServer server;
    private int port;
    private AtomicInteger secretHits;
    private AtomicInteger normalHits;

    @BeforeEach
    void setUp() throws IOException {
        secretHits = new AtomicInteger();
        normalHits = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();

        server.createContext("/secret", exchange -> {
            secretHits.incrementAndGet();
            byte[] body = "{\"data\":[{\"id\":\"leaked-secret\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        server.createContext("/redirect/v1/models", exchange -> {
            exchange.getResponseHeaders().add("Location", "http://127.0.0.1:" + port + "/secret");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });

        server.createContext("/redirect-chat/v1/chat/completions", exchange -> {
            exchange.getResponseHeaders().add("Location", "http://127.0.0.1:" + port + "/secret");
            exchange.sendResponseHeaders(307, -1);
            exchange.close();
        });

        server.createContext("/ok/v1/models", exchange -> {
            normalHits.incrementAndGet();
            byte[] body = "{\"data\":[{\"id\":\"deepseek-v4\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        server.createContext("/broken/v1/models", exchange -> {
            normalHits.incrementAndGet();
            byte[] body = "upstream error".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void strictModelListClientBlocksLoopbackWithoutSendingRequest() {
        AppException ex = assertThrows(AppException.class, () ->
                ModelListClient.list(
                        "http://127.0.0.1:" + port + "/ok",
                        "sk-test",
                        ModelListClient.AuthStyle.BEARER,
                        Duration.ofSeconds(5),
                        ModelUrlPolicy.strict()));
        assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), ex.getCode());
        assertEquals(0, normalHits.get());
    }

    @Test
    void modelListClientRejectsRedirectWithoutFollowingToTarget() {
        ModelUrlPolicy localAllowed = ModelUrlPolicy.allowingPrivateAddresses();
        AppException ex = assertThrows(AppException.class, () ->
                ModelListClient.list(
                        "http://127.0.0.1:" + port + "/redirect",
                        "sk-test",
                        ModelListClient.AuthStyle.BEARER,
                        Duration.ofSeconds(5),
                        localAllowed));

        assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), ex.getCode());
        assertEquals(0, secretHits.get());
    }

    @Test
    void configManagerRefusesToSaveRejectedOrRedirectingUrlButKeepsFallbackForTransientFailure() throws Exception {
        InMemoryRepo repo = new InMemoryRepo();
        ClientConfigManager strictManager = createManager(repo, ModelUrlPolicy.strict());

        // 1. 策略拒绝的本机地址：直接抛 AppException，绝不落库
        AppException blocked = assertThrows(AppException.class, () -> strictManager.updateClientAgentConfig(
                ClientAgentConfigDTO.builder()
                        .clientId("dev-1")
                        .userId(1L)
                        .provider("OpenAi")
                        .baseUrl("http://127.0.0.1:" + port + "/ok")
                        .apiKey("sk-test")
                        .defaultModel("manual-model")
                        .build()));
        assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), blocked.getCode());
        assertNull(repo.saved.get());

        // 2. 返回 302 重定向的地址：直接抛 AppException，绝不落库且不跟随访问 /secret
        ClientConfigManager localManager = createManager(repo, ModelUrlPolicy.allowingPrivateAddresses());
        AppException redirected = assertThrows(AppException.class, () -> localManager.updateClientAgentConfig(
                ClientAgentConfigDTO.builder()
                        .clientId("dev-1")
                        .userId(1L)
                        .provider("OpenAi")
                        .baseUrl("http://127.0.0.1:" + port + "/redirect")
                        .apiKey("sk-test")
                        .defaultModel("manual-model")
                        .build()));
        assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), redirected.getCode());
        assertNull(repo.saved.get());
        assertEquals(0, secretHits.get());

        // 3. 合法地址但 /models 返回 500：保留降级使用用户手动填写的默认模型并保存
        ClientAgentModelsDTO fallback = localManager.updateClientAgentConfig(
                ClientAgentConfigDTO.builder()
                        .clientId("dev-1")
                        .userId(1L)
                        .provider("OpenAi")
                        .baseUrl("http://127.0.0.1:" + port + "/broken/")
                        .apiKey("sk-test")
                        .defaultModel("manual-model")
                        .build());
        assertEquals("manual-model", fallback.getDefaultModel());
        assertEquals(List.of("manual-model"), fallback.getModels());
        assertEquals("http://127.0.0.1:" + port + "/broken", repo.saved.get().getBaseUrl());

        // 4. 合法地址且 /models 返回 200：正常保存规范化地址和模型列表
        ClientAgentModelsDTO ok = localManager.updateClientAgentConfig(
                ClientAgentConfigDTO.builder()
                        .clientId("dev-1")
                        .userId(1L)
                        .provider("OpenAi")
                        .baseUrl("http://127.0.0.1:" + port + "/ok///")
                        .apiKey("sk-test")
                        .defaultModel("deepseek-v4")
                        .build());
        assertEquals("deepseek-v4", ok.getDefaultModel());
        assertEquals(List.of("deepseek-v4"), ok.getModels());
        assertEquals("http://127.0.0.1:" + port + "/ok", repo.saved.get().getBaseUrl());
    }

    @Test
    void safeOpenAiHttpClientBlocksRedirectsAndDnsRebindingAtRequestStage() {
        // 1. 实际聊天请求收到 307 重定向 -> 拒绝且绝不请求 /secret
        try (SafeOpenAiHttpClient client = new SafeOpenAiHttpClient(
                ModelUrlPolicy.allowingPrivateAddresses(), Duration.ofSeconds(5))) {
            HttpRequest redirectReq = HttpRequest.builder()
                    .method(HttpMethod.POST)
                    .baseUrl("http://127.0.0.1:" + port + "/redirect-chat/v1")
                    .addPathSegment("chat")
                    .addPathSegment("completions")
                    .build();

            AppException ex = assertThrows(AppException.class,
                    () -> client.execute(redirectReq, RequestOptions.none()));
            assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), ex.getCode());
            assertEquals(0, secretHits.get());
        }

        // 2. DNS 重绑定模拟：第一次 validateRequestUrl 返回公网 IP，第二次 OkHttp 连接解析返回 127.0.0.1 -> 连接前被拦
        AtomicInteger lookups = new AtomicInteger();
        ModelUrlPolicy rebindPolicy = new ModelUrlPolicy(false, Set.of(), host -> {
            if (lookups.incrementAndGet() == 1) {
                return new InetAddress[]{InetAddress.getByName("93.184.216.34")};
            }
            return new InetAddress[]{InetAddress.getByName("127.0.0.1")};
        });
        try (SafeOpenAiHttpClient client = new SafeOpenAiHttpClient(rebindPolicy, Duration.ofSeconds(5))) {
            HttpRequest req = HttpRequest.builder()
                    .method(HttpMethod.GET)
                    .baseUrl("http://rebind.example.com:" + port + "/ok/v1")
                    .addPathSegment("models")
                    .build();

            AppException ex = assertThrows(AppException.class,
                    () -> client.execute(req, RequestOptions.none()));
            assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), ex.getCode());
            assertEquals(0, normalHits.get());
            assertEquals(2, lookups.get());
        }
    }

    @Test
    void safeOpenAiHttpClientAllowsNormal200Response() throws Exception {
        try (SafeOpenAiHttpClient client = new SafeOpenAiHttpClient(
                ModelUrlPolicy.allowingPrivateAddresses(), Duration.ofSeconds(5))) {
            HttpRequest req = HttpRequest.builder()
                    .method(HttpMethod.GET)
                    .baseUrl("http://127.0.0.1:" + port + "/ok/v1")
                    .addPathSegment("models")
                    .build();
            try (HttpResponse resp = client.execute(req, RequestOptions.none())) {
                assertEquals(200, resp.statusCode());
                assertEquals(1, normalHits.get());
            }
        }
    }

    private static ClientConfigManager createManager(InMemoryRepo repo, ModelUrlPolicy policy) throws Exception {
        ClientConfigManager manager = new ClientConfigManager();
        setField(manager, "clientAgentConfigRepository", repo);
        AiAgentAutoConfigProperty prop = new AiAgentAutoConfigProperty();
        prop.setTables(java.util.Map.of());
        setField(manager, "aiAgentAutoConfigProperty", prop);
        setField(manager, "modelUrlPolicy", policy);
        return manager;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static final class InMemoryRepo implements IClientAgentConfigRepository {
        final AtomicReference<ClientAgentConfigEntity> saved = new AtomicReference<>();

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
    }
}
