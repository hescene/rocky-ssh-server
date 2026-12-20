package cn.syo.test.api.model;

import cn.syo.domain.common.CommonTools;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;

/**
 * @author syo
 * @description SpringAi框架Api测试套
 * @date 2026-10-15 18:12
 */
@Slf4j
public class SprintAiApiTest {
    public static void main(String[] args) {
        // 1. 创建模型客户端（Spring AI 2.0 直接在 OpenAiChatOptions 配置 baseUrl 和 apiKey）
        OpenAiChatModel model = OpenAiChatModel.builder()
                .options(OpenAiChatOptions.builder()
                        .baseUrl("https://api.deepseek.com/v1")
                        .apiKey(CommonTools.requireEnv("DEEPSEEK_API_KEY"))
                        .model("deepseek-flash")
                        .build())
                .build();

        // 3. 无记忆聊天
        String prompt = "Typescript能开发什么应用？";
        String resp = model.call(prompt);
        log.info("测试结果: {}", resp);
    }
}
