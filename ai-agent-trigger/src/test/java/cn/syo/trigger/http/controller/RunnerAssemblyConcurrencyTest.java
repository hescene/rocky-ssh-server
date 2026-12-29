package cn.syo.trigger.http.controller;

import cn.syo.api.model.req.ClientAgentConfigUpdateReqDTO;
import cn.syo.api.response.Response;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO.AgentModule;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.repository.IClientAgentConfigRepository;
import cn.syo.domain.agent.service.armory.ArmoryService;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.model.entity.ClientAgentModelConfigEntity;
import cn.syo.domain.client.service.config.impl.ClientConfigManager;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.domain.common.ModelUrlPolicy;
import cn.syo.domain.user.context.AuthContext;
import cn.syo.types.exception.AppException;
import cn.syo.types.exception.ExceptionCause;
import com.google.adk.agents.LlmAgent;
import com.google.adk.runner.InMemoryRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.context.support.GenericApplicationContext;

import java.net.InetAddress;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** 同一 Runner 的并发装配，以及装配途中更新配置。配置的保存和失效走真实的 ClientConfigManager。 */
@Timeout(30)
class RunnerAssemblyConcurrencyTest {

    private static final String APP = "RockySSHAgent";
    private static final long USER = 42L;
    private static final long OTHER_USER = 43L;

    private final GenericApplicationContext context = new GenericApplicationContext();
    private final ClientConfigServiceController controller = new ClientConfigServiceController();
    /** 每次装配实际使用的密钥，按开始顺序记录 */
    private final List<String> assembledKeys = new CopyOnWriteArrayList<>();
    private final CountDownLatch entered = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    /** 首次查询 Runner 得到结果后、返回前执行一次 */
    private final AtomicReference<Runnable> afterFirstLookup = new AtomicReference<>();
    /** 首次查到已注册的 Runner 之前执行一次 */
    private final AtomicReference<Runnable> beforeFirstHit = new AtomicReference<>();
    private volatile String blockedKey;
    private volatile String failingKey;

    @BeforeEach
    void setUp() throws Exception {
        context.refresh();
        var visitor = new ApplicationContextVisitor() {
            @Override
            @SuppressWarnings("unchecked")
            public Object getBean(String beanName) {
                if (context.containsBeanDefinition(beanName)) {
                    Runnable hit = beforeFirstHit.getAndSet(null);
                    if (hit != null) hit.run();
                }
                Object bean = super.getBean(beanName);
                Runnable hook = afterFirstLookup.getAndSet(null);
                if (hook != null) hook.run();
                return bean;
            }
        };
        inject(ApplicationContextVisitor.class, visitor, "applicationContext", context);
        var policy = ModelUrlPolicy.strict(host -> new InetAddress[]{InetAddress.getByName("8.8.8.8")});
        var manager = new ClientConfigManager();
        inject(ClientConfigManager.class, manager, "clientAgentConfigRepository", new InMemoryRepository());
        inject(ClientConfigManager.class, manager, "aiAgentAutoConfigProperty", template());
        inject(ClientConfigManager.class, manager, "applicationContextVisitor", visitor);
        inject(ClientConfigManager.class, manager, "modelUrlPolicy", policy);

        Class<?> type = ClientConfigServiceController.class;
        inject(type, controller, "clientConfigManager", manager);
        inject(type, controller, "aiAgentAutoConfigProperty", template());
        inject(type, controller, "applicationContextVisitor", visitor);
        inject(type, controller, "modelUrlPolicy", policy);
        inject(type, controller, "armoryService", new ArmoryService() {
            @Override
            public <T> void dynamicArmoryClientAgents(AiAgentConfigTableVO table, Class<T> end) {
                String key = table.getAgentModule().getAiApi().getApiKey();
                assembledKeys.add(key);
                if (key.equals(blockedKey)) {
                    entered.countDown();
                    await(release);
                }
                if (key.equals(failingKey)) {
                    throw new AppException(ExceptionCause.MODEL_ASSEMBLY_FAILED);
                }
                visitor.registerBean(table.getAgentApp().getId() + "-agent", AiAgentRegisterVO.class,
                        AiAgentRegisterVO.builder().agentDesc(key).runner(new InMemoryRunner(
                                LlmAgent.builder().name("test_agent").model("test").build(), "app")).build());
            }
        });
    }

    @AfterEach
    void cleanUp() {
        release.countDown();
        AuthContext.clear();
        context.close();
    }

    @Test
    void concurrentRequestsShareOneAssembly() throws Exception {
        saveKey(USER, "key");
        blockedKey = "key";
        var first = start(() -> select(USER));
        await(entered);
        var second = start(() -> select(USER));
        waitUntilBlocked(second);
        release.countDown();

        assertEquals(Boolean.TRUE, first.result().getData());
        assertEquals(Boolean.TRUE, second.result().getData());
        assertEquals(List.of("key"), assembledKeys);
    }

    @Test
    void requestThatLookedUpBeforeAssemblyFinishedReusesTheResult() throws Exception {
        saveKey(USER, "key");
        // 本请求查到 Runner 不存在之后，另一请求完整地装配完
        afterFirstLookup.set(() -> assertEquals(Boolean.TRUE, start(() -> select(USER)).result().getData()));

        assertEquals(Boolean.TRUE, select(USER).getData());
        assertEquals(List.of("key"), assembledKeys);
    }

    @Test
    void configurationSavedDuringAssemblyWinsOverTheOldOne() throws Exception {
        saveKey(USER, "old-key");
        blockedKey = "old-key";
        var selecting = start(() -> select(USER));
        await(entered);
        saveKey(USER, "new-key");
        release.countDown();

        assertEquals(Boolean.TRUE, selecting.result().getData());
        assertEquals("new-key", registeredKey(USER));
        assertEquals(List.of("old-key", "new-key"), assembledKeys);
    }

    @Test
    void configurationSavedJustAfterRegistrationIsNotReportedAsFailure() throws Exception {
        saveKey(USER, "old-key");
        beforeFirstHit.set(() -> saveKey(USER, "new-key"));

        assertEquals(Boolean.TRUE, select(USER).getData());
        assertEquals("new-key", registeredKey(USER));
    }

    @Test
    void oldRunnerIsDroppedWhenRebuildingWithNewConfigurationFails() throws Exception {
        saveKey(USER, "old-key");
        blockedKey = "old-key";
        failingKey = "new-key";
        var selecting = start(() -> select(USER));
        await(entered);
        saveKey(USER, "new-key");
        release.countDown();

        assertEquals(ExceptionCause.MODEL_ASSEMBLY_FAILED.code(), selecting.result().getCode());
        assertNull(registeredKey(USER));
    }

    @Test
    void waitingRequestsShareFailureAndLaterRequestRetries() throws Exception {
        saveKey(USER, "key");
        blockedKey = "key";
        failingKey = "key";
        var first = start(() -> select(USER));
        await(entered);
        var second = start(() -> select(USER));
        waitUntilBlocked(second);
        release.countDown();

        assertEquals(ExceptionCause.MODEL_ASSEMBLY_FAILED.code(), first.result().getCode());
        assertEquals(ExceptionCause.MODEL_ASSEMBLY_FAILED.code(), second.result().getCode());
        assertEquals(1, assembledKeys.size());

        failingKey = null;
        assertEquals(Boolean.TRUE, select(USER).getData());
        assertEquals(2, assembledKeys.size());
    }

    @Test
    void differentUsersDoNotWaitForEachOther() throws Exception {
        saveKey(USER, "key");
        saveKey(OTHER_USER, "other-key");
        blockedKey = "key";
        var blocked = start(() -> select(USER));
        await(entered);

        assertEquals(Boolean.TRUE, start(() -> select(OTHER_USER)).result().getData());
        assertNull(registeredKey(USER));

        release.countDown();
        assertEquals(Boolean.TRUE, blocked.result().getData());
        assertEquals("key", registeredKey(USER));
        assertEquals("other-key", registeredKey(OTHER_USER));
    }

    private Response<Boolean> select(long user) {
        AuthContext.set(user);
        return controller.clientSelectAgentModel(APP, "device", "model");
    }

    private void saveKey(long user, String key) {
        AuthContext.set(user);
        // 未知服务商不会请求模型列表，测试不访问网络
        var response = controller.updateClientAgentConfig(ClientAgentConfigUpdateReqDTO.builder()
                .clientId("device").provider("none").baseUrl("https://models.example.org")
                .apiKey(key).defaultModel("model").build());
        assertEquals("0000", response.getCode());
    }

    private String registeredKey(long user) {
        String name = "DYN-" + APP + "-device-" + user + "-agent";
        return context.containsBean(name) ? context.getBean(name, AiAgentRegisterVO.class).getAgentDesc() : null;
    }

    private record Call(Thread thread, FutureTask<Response<Boolean>> task) {
        Response<Boolean> result() {
            try {
                return task.get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }
    }

    private static Call start(Callable<Response<Boolean>> action) {
        var task = new FutureTask<>(action);
        var thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
        return new Call(thread, task);
    }

    /** 等到请求停在装配或等待上，再继续放行 */
    private static void waitUntilBlocked(Call call) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        // 只认这两种等待，日志等内部锁造成的短暂等待不算
        var waits = Set.of(CountDownLatch.class.getName(), CompletableFuture.class.getName());
        while (Arrays.stream(call.thread().getStackTrace()).noneMatch(frame -> waits.contains(frame.getClassName()))) {
            assertTrue(System.nanoTime() < deadline, "请求没有进入等待");
            Thread.sleep(5);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    private static AiAgentAutoConfigProperty template() {
        var app = new AiAgentConfigTableVO.AgentApp();
        app.setId(APP);
        app.setName(APP);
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
        properties.setTables(Map.of(APP, table));
        return properties;
    }

    private static void inject(Class<?> type, Object target, String name, Object value) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static final class InMemoryRepository implements IClientAgentConfigRepository {
        private final Map<String, ClientAgentConfigEntity> configs = new ConcurrentHashMap<>();

        @Override
        public void updateClientAgentConfig(ClientAgentConfigEntity entity) {
            configs.put(entity.getClientId(), entity);
        }

        @Override
        public ClientAgentConfigEntity getClientAgentConfig(String clientId) {
            return configs.get(clientId);
        }

        @Override
        public ClientAgentModelConfigEntity getClientAgentModelConfig(String clientId) {
            throw new AssertionError("未使用");
        }

        @Override
        public boolean updateClientAgentModelConfig(String clientId, String model) {
            configs.get(clientId).setDefaultModel(model);
            return true;
        }
    }
}
