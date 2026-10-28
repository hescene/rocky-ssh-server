package cn.syo.domain.agent.service.armory.node;

import cn.bugstack.wrench.design.framework.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.types.common.Constants;
import io.netty.util.internal.StringUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.List;

/**
 * @author syo
 * @description Ai Api装配节点
 * @date 2026-10-17 20:42
 */
@Slf4j
@Service
public class AiApiArmoryNode extends AbstractArmorySupport {

    @Resource
    ChatModelArmoryNode chatModelArmoryNode;

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("🛠 AiApiArmoryNode节点开始装配...");

        // 1. 获取框架类型
        String frameType = requestParameter.getAiAgentConfigTableVO().getAgentApp().getFrameType();
        if (StringUtil.isNullOrEmpty(frameType) &&
                !frameType.equals(Constants.FrameType.SPRING_AI) &&
                !frameType.equals(Constants.FrameType.LANG_CHAIN)) {
            log.error("✅ AiApiArmoryNode节点装配失败，原囄1�7 {}", "frameType 不合泄1�7");
            throw new Exception("✅ AiApiArmoryNode节点装配失败，case: frameType不存在或不合泄1�7");
        }

        // 2. 如果框架类型为SpringAi则构建对应的Api对象
        if (frameType.equals(Constants.FrameType.SPRING_AI)) {
            log.info("ℹ️ AiApiArmoryNode装配框架为SpringAi");
            AiAgentConfigTableVO.AgentModule.AiApi aiApi = requestParameter.getAiAgentConfigTableVO().getAgentModule().getAiApi();
            OpenAiApi openAiApi = OpenAiApi.builder()
                    .baseUrl(aiApi.getBaseUrl())
                    .apiKey(aiApi.getApiKey())
                    .completionsPath(StringUtil.isNullOrEmpty(aiApi.getCompletionsPath()) ? "/v1/chat/completions" : aiApi.getCompletionsPath())
                    .embeddingsPath(StringUtil.isNullOrEmpty(aiApi.getEmbeddingsPath()) ? "/v1/embeddings" : aiApi.getEmbeddingsPath())
                    .build();
            dynamicContext.setVal(DynamicContext.CONTEXT_KEY_OPEN_AI_API, openAiApi);
            registerBean("openAiApiBean", OpenAiApi.class, openAiApi);
        }

        // 3. 如果是LangChain则跳过当前节炄1�7
        if (frameType.equals(Constants.FrameType.SPRING_AI) && dynamicContext.getVal(DynamicContext.CONTEXT_KEY_OPEN_AI_API) == null) {
            log.info("❌ AiApiArmoryNode节点装配失败，原囄1�7 {}", "上下文中不存在装配好的节炄1�7");
            throw new Exception("✅ AiApiArmoryNode节点装配失败, case: 上下文中不存在装配好的节炄1�7");
        }

        log.info("✅ AiApiArmoryNode节点装配成功");
        return router(requestParameter, dynamicContext);
    }

    @Override
    public StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> get(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("\uD83D\uDD00 路由到下一个装配节点...");
        return chatModelArmoryNode;
    }
}
