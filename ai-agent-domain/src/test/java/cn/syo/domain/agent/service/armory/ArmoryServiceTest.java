package cn.syo.domain.agent.service.armory;

import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.armory.node.RunnerArmoryNode;
import cn.syo.domain.agent.service.armory.tree.StrategyHandler;
import cn.syo.types.exception.AppException;
import cn.syo.types.exception.ExceptionCause;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ArmoryServiceTest {
    private final Class<?> originalEnd = DefaultArmoryFactory.endArmoryHandler();

    @AfterEach
    void restoreEndNode() {
        DefaultArmoryFactory.setEndArmoryClass(originalEnd);
    }

    @Test
    void dynamicFailureKeepsCauseButHidesInternalDetails() throws Exception {
        var failure = new Exception("internal-provider-detail");
        var service = serviceWith((command, context) -> { throw failure; });
        var error = assertThrows(AppException.class,
                () -> service.dynamicArmoryClientAgents(table("dynamic"), RunnerArmoryNode.class));
        assertSame(failure, error.getCause());
        assertFalse(error.getInfo().isBlank());
        assertFalse(error.getInfo().contains(failure.getMessage()));
    }

    @Test
    void dynamicFailurePreservesModelUrlRejection() throws Exception {
        var rejection = new AppException(ExceptionCause.MODEL_URL_NOT_ALLOWED);
        var service = serviceWith((command, context) -> { throw rejection; });
        assertSame(rejection, assertThrows(AppException.class,
                () -> service.dynamicArmoryClientAgents(table("dynamic"), RunnerArmoryNode.class)));
    }

    @Test
    void staticFailureDoesNotSkipNextApp() throws Exception {
        var attempts = new ArrayList<String>();
        var service = serviceWith((command, context) -> {
            attempts.add(command.getAiAgentConfigTableVO().getAgentApp().getName());
            if (attempts.size() == 1) throw new Exception("first app failed");
            return List.of();
        });
        service.staticArmoryAgents(List.of(table("first"), table("second")));
        assertEquals(List.of("first", "second"), attempts);
    }

    private static ArmoryService serviceWith(
            StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> handler)
            throws ReflectiveOperationException {
        var service = new ArmoryService();
        var factory = ArmoryService.class.getDeclaredField("defaultArmoryFactory");
        factory.setAccessible(true);
        factory.set(service, new DefaultArmoryFactory() {
            @Override
            public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> startArmoryHandler() {
                return handler;
            }
        });
        return service;
    }

    private static AiAgentConfigTableVO table(String name) {
        var table = new AiAgentConfigTableVO();
        var app = new AiAgentConfigTableVO.AgentApp();
        app.setName(name);
        table.setAgentApp(app);
        return table;
    }
}
