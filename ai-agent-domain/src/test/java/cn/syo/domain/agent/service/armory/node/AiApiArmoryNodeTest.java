package cn.syo.domain.agent.service.armory.node;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AiApiArmoryNodeTest {

    @Test
    void appendsVersionPrefixFromCompletionsPathWhenMissing() {
        assertEquals(
                "https://api.deepseek.com/v1",
                AiApiArmoryNode.normalizeBaseUrl("https://api.deepseek.com", "/v1/chat/completions")
        );
        assertEquals(
                "https://api.deepseek.com/v1",
                AiApiArmoryNode.normalizeBaseUrl("https://api.deepseek.com/", "v1/chat/completions")
        );
    }

    @Test
    void doesNotDuplicateExistingVersionPrefix() {
        assertEquals(
                "https://api.deepseek.com/v1",
                AiApiArmoryNode.normalizeBaseUrl("https://api.deepseek.com/v1", "/v1/chat/completions")
        );
    }

    @Test
    void preservesCustomBaseUrlWhenNoCompletionsSuffix() {
        assertEquals(
                "https://custom.example.com/openai/v2",
                AiApiArmoryNode.normalizeBaseUrl("https://custom.example.com/openai/v2/", "/custom")
        );
    }
}
