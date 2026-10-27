package cn.syo.test.api.model;

import cn.syo.domain.common.CommonTools;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;

/**
 * @author syo
 * @description SpringAi框架Api测试套
 * @date 2026-10-15 18:12
 */
@Slf4j
public class SprintAiApiTest {
    public static void main(String[] args) {
        // 1. 创建API信息
        OpenAiApi openApi = OpenAiApi.builder()
                .baseUrl("https://api.deepseek.com")
                .apiKey(CommonTools.requireEnv("DEEPSEEK_API_KEY"))
                .build();

        // 2. 创建模型客户端
        OpenAiChatModel model = OpenAiChatModel.builder()
                .openAiApi(openApi)
                .defaultOptions(OpenAiChatOptions.builder().model("deepseek-flash").build()).build();

        // 3. 无记忆聊天
        String prompt = "Typescript能开发什么应用？";
        String resp = model.call(prompt);
        log.info("测试结果: {}", resp);
    }
}
