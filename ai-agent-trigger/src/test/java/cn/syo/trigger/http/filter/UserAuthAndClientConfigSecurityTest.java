package cn.syo.trigger.http.filter;

import cn.syo.api.model.req.ClientAgentConfigUpdateReqDTO;
import cn.syo.api.response.Response;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.armory.ArmoryService;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.service.config.IClientConfigManager;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.domain.common.ModelUrlPolicy;
import cn.syo.domain.user.context.AuthContext;
import cn.syo.domain.user.model.vo.UserAuthProperties;
import cn.syo.domain.user.service.auth.impl.JwtTokenService;
import cn.syo.trigger.http.controller.ClientConfigServiceController;
import cn.syo.types.exception.ExceptionCause;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserAuthAndClientConfigSecurityTest {

    @AfterEach
    void clearAuth() {
        AuthContext.clear();
    }

    @Test
    void authFilterRequiresValidTokenForAllModelConfigAndChatEndpoints() throws Exception {
        UserAuthProperties props = new UserAuthProperties();
        props.setJwtSecret("0123456789abcdef0123456789abcdef");
        props.setAccessMinutes(30);
        JwtTokenService jwt = new JwtTokenService();
        setField(jwt, "userAuthProperties", props);
        String validToken = jwt.issue(42L, "alice");

        UserAuthFilter filter = new UserAuthFilter();
        setField(filter, "jwtTokenService", jwt);
        setField(filter, "objectMapper", new ObjectMapper());

        // 1. 三个模型配置接口 + 聊天/票据接口无 token 或非法 token 一律返回 401
        for (String path : List.of(
                "/ai-agent/api/v1/update_client_agent_config",
                "/ai-agent/api/v1/get_client_agent_models",
                "/ai-agent/api/v1/client_select_agent_model",
                "/ai-agent/api/v1/stream_chat",
                "/ai-agent/api/v1/ws_ticket")) {
            FilterResult missing = runFilter(filter, "POST", path, null);
            assertEquals(401, missing.status, "missing token should be 401: " + path);
            assertFalse(missing.passed, "chain must not run without token: " + path);
            assertTrue(missing.body.contains(ExceptionCause.TOKEN_EXPIRES_ERROR.code()));

            FilterResult invalid = runFilter(filter, "POST", path, "Bearer invalid.token.value");
            assertEquals(401, invalid.status, "invalid token should be 401: " + path);
            assertFalse(invalid.passed);
        }

        // 2. 携带有效 token 放行且在请求期内绑定 AuthContext，结束后清理
        FilterResult authed = runFilter(filter, "POST", "/ai-agent/api/v1/update_client_agent_config", "Bearer " + validToken);
        assertEquals(200, authed.status);
        assertTrue(authed.passed);
        assertEquals(42L, authed.seenUserId);
        assertNull(AuthContext.userId());

        // 3. 登录、注册、刷新令牌和 OPTIONS 预检仍放行
        for (String openPath : List.of(
                "/ai-agent/api/v1/auth/login",
                "/ai-agent/api/v1/auth/register",
                "/ai-agent/api/v1/auth/refresh_token")) {
            FilterResult res = runFilter(filter, "POST", openPath, null);
            assertTrue(res.passed, "whitelist path should pass: " + openPath);
        }
        assertTrue(runFilter(filter, "OPTIONS", "/ai-agent/api/v1/update_client_agent_config", null).passed);
    }

    @Test
    void controllerRequiresAuthenticatedUserAndBlocksDisallowedUrlBeforeDynamicArmory() throws Exception {
        AtomicBoolean armoryCalled = new AtomicBoolean(false);
        IClientConfigManager manager = (IClientConfigManager) Proxy.newProxyInstance(
                IClientConfigManager.class.getClassLoader(),
                new Class<?>[]{IClientConfigManager.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "updateClientAgentDefaultModel" -> true;
                    case "getClientAgentConfig" -> ClientAgentConfigEntity.builder()
                            .clientId("device-1-42")
                            .provider("OpenAi")
                            .baseUrl("http://127.0.0.1:11434")
                            .apiKey("sk-test")
                            .build();
                    default -> throw new AssertionError("Unexpected manager call: " + method.getName());
                });

        AiAgentAutoConfigProperty props = new AiAgentAutoConfigProperty();
        AiAgentConfigTableVO table = new AiAgentConfigTableVO();
        AiAgentConfigTableVO.AgentApp app = new AiAgentConfigTableVO.AgentApp();
        app.setId("RockySSHAgent");
        app.setName("RockySSHAgent");
        table.setAgentApp(app);
        AiAgentConfigTableVO.AgentModule module = new AiAgentConfigTableVO.AgentModule();
        AiAgentConfigTableVO.AgentModule.AiApi aiApi = new AiAgentConfigTableVO.AgentModule.AiApi();
        module.setAiApi(aiApi);
        AiAgentConfigTableVO.AgentModule.ChatModel model = new AiAgentConfigTableVO.AgentModule.ChatModel();
        module.setModels(new java.util.ArrayList<>(List.of(model)));
        AiAgentConfigTableVO.AgentModule.Agent agent = new AiAgentConfigTableVO.AgentModule.Agent();
        agent.setAgentId("RockySSHAgent");
        agent.setAgentName("RockySSHAgent");
        module.setAgents(new java.util.ArrayList<>(List.of(agent)));
        table.setAgentModule(module);
        props.setTables(Map.of("RockySSHAgent", table));

        ApplicationContextVisitor visitor = new ApplicationContextVisitor() {
            @Override
            public Object getBean(String beanName) {
                return null;
            }
        };

        ArmoryService armoryService = new ArmoryService() {
            @Override
            public <T> void dynamicArmoryClientAgents(AiAgentConfigTableVO vo, Class<T> endNodeClass) {
                armoryCalled.set(true);
            }
        };

        ClientConfigServiceController controller = new ClientConfigServiceController();
        setField(controller, "clientConfigManager", manager);
        setField(controller, "aiAgentAutoConfigProperty", props);
        setField(controller, "applicationContextVisitor", visitor);
        setField(controller, "armoryService", armoryService);
        setField(controller, "modelUrlPolicy", ModelUrlPolicy.strict());

        // 1. 未登录直接调用三个模型配置接口一律抛出 401
        ClientAgentConfigUpdateReqDTO req = new ClientAgentConfigUpdateReqDTO();
        req.setClientId("device-1");
        ResponseStatusException ex1 = assertThrows(ResponseStatusException.class,
                () -> controller.updateClientAgentConfig(req));
        assertEquals(HttpStatus.UNAUTHORIZED, ex1.getStatusCode());

        ResponseStatusException ex2 = assertThrows(ResponseStatusException.class,
                () -> controller.getClientAgentModels("device-1"));
        assertEquals(HttpStatus.UNAUTHORIZED, ex2.getStatusCode());

        ResponseStatusException ex3 = assertThrows(ResponseStatusException.class,
                () -> controller.clientSelectAgentModel("RockySSHAgent", "device-1", "deepseek-v4"));
        assertEquals(HttpStatus.UNAUTHORIZED, ex3.getStatusCode());

        // 2. 已登录但存储配置中的 baseUrl 违反 URL 策略时，装配阶段直接拦截并返回 101，不触发 armoryService
        AuthContext.set(42L);
        Response<Boolean> selectResp = controller.clientSelectAgentModel("RockySSHAgent", "device-1", "deepseek-v4");
        assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), selectResp.getCode());
        assertFalse(armoryCalled.get());
    }

    private record FilterResult(int status, boolean passed, Long seenUserId, String body) {}

    private static FilterResult runFilter(UserAuthFilter filter, String method, String uri, String authHeader) throws Exception {
        AtomicInteger status = new AtomicInteger(200);
        AtomicBoolean passed = new AtomicBoolean(false);
        AtomicReference<Long> seenUserId = new AtomicReference<>();
        StringWriter writer = new StringWriter();

        HttpServletRequest req = (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, m, args) -> switch (m.getName()) {
                    case "getRequestURI" -> uri;
                    case "getMethod" -> method;
                    case "getHeader" -> "Authorization".equalsIgnoreCase((String) args[0]) ? authHeader : null;
                    case "getAttribute" -> null;
                    case "setAttribute", "removeAttribute" -> null;
                    default -> null;
                });

        HttpServletResponse resp = (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(),
                new Class<?>[]{HttpServletResponse.class},
                (proxy, m, args) -> switch (m.getName()) {
                    case "setStatus" -> {
                        status.set((Integer) args[0]);
                        yield null;
                    }
                    case "getWriter" -> new PrintWriter(writer);
                    case "setContentType", "setCharacterEncoding" -> null;
                    default -> null;
                });

        FilterChain chain = (r, s) -> {
            passed.set(true);
            seenUserId.set(AuthContext.userId());
        };

        filter.doFilter(req, resp, chain);
        return new FilterResult(status.get(), passed.get(), seenUserId.get(), writer.toString());
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
