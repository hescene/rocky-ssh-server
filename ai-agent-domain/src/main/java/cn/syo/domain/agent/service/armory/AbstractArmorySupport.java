package cn.syo.domain.agent.service.armory;

import cn.syo.domain.agent.service.armory.tree.AbstractMultiThreadStrategyRouter;
import cn.syo.domain.agent.service.armory.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.armory.node.RunnerArmoryNode;
import cn.syo.domain.common.ApplicationContextVisitor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * @author syo
 * @description 抽象装配节点支持类
 * @date 2026-10-17 20:35
 */
public abstract class AbstractArmorySupport extends AbstractMultiThreadStrategyRouter<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> {

    protected final Logger log = LoggerFactory.getLogger(AbstractArmorySupport.class);

    @Resource
    protected ApplicationContextVisitor applicationContextVisitor;

    @Override
    protected void multiThread(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws ExecutionException, InterruptedException, TimeoutException {

    }

    @Override
    @SuppressWarnings("all")
    public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> get(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("\uD83D\uDD00 路由到下一个装配节点...");
        Class clazz = DefaultArmoryFactory.endArmoryHandler();

        if (clazz.isInstance(this)) {
            return defaultStrategyHandler;
        }
        return getNextIfNoEndNode(requestParameter, dynamicContext);
    }

    protected abstract StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> getNextIfNoEndNode(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception;
}
