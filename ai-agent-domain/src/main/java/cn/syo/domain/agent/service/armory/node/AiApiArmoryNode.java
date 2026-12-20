package cn.syo.domain.agent.service.armory.node;

import cn.syo.domain.agent.service.armory.tree.StrategyHandler;
import cn.syo.domain.agent.model.entity.ArmoryCommandEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.service.armory.AbstractArmorySupport;
import cn.syo.domain.agent.service.armory.context.DynamicContext;
import cn.syo.types.common.Constants;
import io.netty.util.internal.StringUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.List;

/**
 * @author syo
 * @description Ai Api装配节点
 * @date 2026-10-17 20:42
 */
@Slf4j
@Service
public class AiApiArmoryNode extends AbstractArmorySupport {

    /**
     * Spring AI 2.0 OpenAI 模型基于官方 OpenAI Java SDK，不再使用旧版 OpenAiApi 类，
     * 而是直接通过 baseUrl + apiKey 构建不可变的 OpenAiChatOptions。
     */
    public record OpenAiEndpointConfig(String baseUrl, String apiKey) {}

    @Resource
    private ChatModelArmoryNode chatModelArmoryNode;

    @Override
    protected List<AiAgentRegisterVO> doApply(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        log.info("🛠 AiApiArmoryNode节点开始装配...");

        // 1. 获取框架类型
        String frameType = requestParameter.getAiAgentConfigTableVO().getAgentApp().getFrameType();
        if (StringUtil.isNullOrEmpty(frameType) &&
                !frameType.equals(Constants.FrameType.SPRING_AI) &&
                !frameType.equals(Constants.FrameType.LANG_CHAIN)) {
            log.error("❌ AiApiArmoryNode节点装配失败，原因： {}", "frameType 不合法");
            throw new Exception("❌ AiApiArmoryNode节点装配失败，case: frameType不存在或不合法");
        }

        // 2. 如果框架类型为SpringAi则构建对应的端点配置
        if (frameType.equals(Constants.FrameType.SPRING_AI)) {
            log.info("ℹ️ AiApiArmoryNode装配框架为SpringAi");
            AiAgentConfigTableVO.AgentModule.AiApi aiApi = requestParameter.getAiAgentConfigTableVO().getAgentModule().getAiApi();
            String resolvedBaseUrl = normalizeBaseUrl(aiApi.getBaseUrl(), aiApi.getCompletionsPath());
            dynamicContext.setVal(DynamicContext.CONTEXT_KEY_OPEN_AI_API,
                    new OpenAiEndpointConfig(resolvedBaseUrl, aiApi.getApiKey()));
        }

        // 3. 校验上下文
        if (frameType.equals(Constants.FrameType.SPRING_AI) && dynamicContext.getVal(DynamicContext.CONTEXT_KEY_OPEN_AI_API) == null) {
            log.info("❌ AiApiArmoryNode节点装配失败，原因：{}", "上下文中不存在装配好的节点");
            throw new Exception("❌ AiApiArmoryNode节点装配失败, case: 上下文中不存在装配好的节点");
        }

        log.info("✅ AiApiArmoryNode节点装配成功");
        return router(requestParameter, dynamicContext);
    }

    /**
     * 兼容旧配置（如 baseUrl=<a href="https://api.deepseek.com">...</a> + completionsPath=/v1/chat/completions），
     * 为 OpenAI Java SDK 规范化 baseUrl（自动保留 /v1 前缀）。
     */
    public static String normalizeBaseUrl(String baseUrl, String completionsPath) {
        if (StringUtil.isNullOrEmpty(baseUrl)) {
            return "https://api.openai.com/v1";
        }
        String cleanBase = baseUrl.trim().replaceAll("/+$", "");
        String path = StringUtil.isNullOrEmpty(completionsPath) ? "/v1/chat/completions" : completionsPath.trim();
        String suffix = "/chat/completions";
        if (path.endsWith(suffix)) {
            String prefix = path.substring(0, path.length() - suffix.length()).replaceAll("/+$", "");
            if (!prefix.isEmpty() && !cleanBase.endsWith(prefix)) {
                return cleanBase + (prefix.startsWith("/") ? prefix : "/" + prefix);
            }
        }
        return cleanBase;
    }

    @Override
    protected StrategyHandler<ArmoryCommandEntity, DynamicContext, List<AiAgentRegisterVO>> getNextIfNoEndNode(ArmoryCommandEntity requestParameter, DynamicContext dynamicContext) throws Exception {
        return chatModelArmoryNode;
    }
}
