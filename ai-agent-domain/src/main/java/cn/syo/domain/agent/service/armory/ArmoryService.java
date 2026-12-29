package cn.syo.domain.agent.service.armory;

import cn.syo.domain.agent.service.armory.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.IArmoryService;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.armory.node.ChatModelArmoryNode;
import cn.syo.types.exception.AppException;
import cn.syo.types.exception.ExceptionCause;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.List;

/**
 * @author syo
 * @description 装配服务
 * @date 2026-10-17 20:45
 */
@Slf4j
@Service
public class ArmoryService implements IArmoryService {

    @Resource
    private DefaultArmoryFactory defaultArmoryFactory;

    @Override
    public void staticArmoryAgents(List<AiAgentConfigTableVO> agentTables) {
        log.info("🚀 开始装配所有Agent App...");
        for (var agentTable : agentTables) {
            log.info("🚀 开始装配Agent App：{}", agentTable.getAgentApp().getName());

            // 单个Agent App组装失败不影响其他Agent App继续组装
            try {
                // 设置组装结束节点
                DefaultArmoryFactory.setEndArmoryClass(ChatModelArmoryNode.class);
                StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> handler =
                        defaultArmoryFactory.startArmoryHandler();
                handler.apply(ArmoryCommandEntity.builder().aiAgentConfigTableVO(agentTable).build(), new DynamicContext());
            } catch (Exception e) {
                log.error("✅ 装配Agent App：{}失败, 失败原因: {}", agentTable.getAgentApp().getName(), e.getMessage());
            }
            // log.info("✅ 装配Agent App：{}成功...", agentTable.getAgentApp().getName());
        }
    }

    @Override
    public <T> void dynamicArmoryClientAgents(AiAgentConfigTableVO dynamicSshAgentConfig, Class<T> endArmoryClazz) {

        log.info("🚀 开始动态装配Agent App：{}", dynamicSshAgentConfig.getAgentApp().getName());
        try {
            // 设置组装结束节点
            DefaultArmoryFactory.setEndArmoryClass(endArmoryClazz);

            // 从开始节点装配
            StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> handler =
                    defaultArmoryFactory.startArmoryHandler();

            // 创建上下文
            handler.apply(ArmoryCommandEntity.builder().aiAgentConfigTableVO(dynamicSshAgentConfig).build(),
                    new DynamicContext());
        } catch (AppException e) {
            // 保留地址策略等已有的业务错误码。
            throw e;
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            // 第三方异常文本可能包含请求配置，只向客户端返回固定提示。
            log.error("动态装配 Agent 失败，应用={}，异常类型={}",
                    dynamicSshAgentConfig.getAgentApp().getName(), e.getClass().getName());
            var failure = ExceptionCause.MODEL_ASSEMBLY_FAILED;
            throw new AppException(failure.code(), failure.msg(), e);
        }
    }
}
