package cn.syo.test.api.model;

import cn.syo.domain.common.CommonTools;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;

/**
 * @author syo
 * @description LangChain创建LLM客户端API
 * @date 2026-10-15 18:59
 */
@Slf4j
public class LangChainApiTest {
    public static void main(String[] args) {
        OpenAiChatModel llmClient = OpenAiChatModel.builder()
                .baseUrl("https://totokens.cc")
                .apiKey(CommonTools.requireEnv("OPENAI_API_KEY"))
                .modelName("gpt-6-astra")
                .build();

        String prompt = "TypeScript如何实现炫酷的动效？";
        String resp = llmClient.chat(prompt);
        log.info("测试结果: {}", resp);
    }
}
