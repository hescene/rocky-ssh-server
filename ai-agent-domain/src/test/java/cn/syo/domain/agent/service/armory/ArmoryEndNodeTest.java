package cn.syo.domain.agent.service.armory;

import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.armory.node.ChatModelArmoryNode;
import cn.syo.domain.agent.service.armory.node.RunnerArmoryNode;
import cn.syo.domain.agent.service.armory.tree.StrategyHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 启动装配停在模型，用户装配走到 Runner，两者交错执行时互不影响。节点只替换装配内容，路由走真实代码。 */
@Timeout(30)
class ArmoryEndNodeTest {

    private final ArmoryService service = new ArmoryService();
    private final List<String> visited = new CopyOnWriteArrayList<>();
    private final CountDownLatch entered = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    /** 在模型节点停住的应用 */
    private volatile String blockedApp;

    @BeforeEach
    void setUp() throws Exception {
        var runnerNode = new RunnerArmoryNode() {
            @Override
            protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity command, DynamicContext context) throws Exception {
                visited.add(appName(command) + ":runner");
                return router(command, context);
            }
        };
        var modelNode = new ChatModelArmoryNode() {
            @Override
            protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity command, DynamicContext context) throws Exception {
                visited.add(appName(command) + ":model");
                if (appName(command).equals(blockedApp)) {
                    entered.countDown();
                    assertTrue(release.await(10, TimeUnit.SECONDS));
                }
                return router(command, context);
            }

            @Override
            protected StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> getNextIfNoEndNode(
                    ArmoryCommandEntity command, DynamicContext context) {
                return runnerNode;
            }
        };
        var factory = ArmoryService.class.getDeclaredField("defaultArmoryFactory");
        factory.setAccessible(true);
        factory.set(service, new DefaultArmoryFactory() {
            @Override
            public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> startArmoryHandler() {
                return modelNode;
            }
        });
    }

    @Test
    void startupAssemblyDoesNotStopUserAssemblyBeforeRunner() throws Exception {
        blockedApp = "user";
        var user = CompletableFuture.runAsync(this::assembleForUser);
        assertTrue(entered.await(10, TimeUnit.SECONDS));
        assembleAtStartup();
        release.countDown();
        user.get(10, TimeUnit.SECONDS);

        assertEquals(List.of("user:model", "startup:model", "user:runner"), visited);
    }

    @Test
    void userAssemblyDoesNotPushStartupAssemblyPastModel() throws Exception {
        blockedApp = "startup";
        var startup = CompletableFuture.runAsync(this::assembleAtStartup);
        assertTrue(entered.await(10, TimeUnit.SECONDS));
        assembleForUser();
        release.countDown();
        startup.get(10, TimeUnit.SECONDS);

        assertEquals(List.of("startup:model", "user:model", "user:runner"), visited);
    }

    private void assembleAtStartup() {
        service.staticArmoryAgents(List.of(table("startup")));
    }

    private void assembleForUser() {
        service.dynamicArmoryClientAgents(table("user"), RunnerArmoryNode.class);
    }

    private static String appName(ArmoryCommandEntity command) {
        return command.getAiAgentConfigTableVO().getAgentApp().getName();
    }

    private static AiAgentConfigTableVO table(String name) {
        var app = new AiAgentConfigTableVO.AgentApp();
        app.setName(name);
        var table = new AiAgentConfigTableVO();
        table.setAgentApp(app);
        return table;
    }
}
