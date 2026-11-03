package cn.syo.domain.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 根据 baseUrl + apiKey 拉取提供商的模型列表。
 * 兼容 OpenAI 协议、Anthropic、Gemini、Ollama /api/tags 四种响应形状。
 */
public final class ModelListClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** HttpClient 线程安全，全局复用一个 */
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public enum AuthStyle {
        /** OpenAI 兼容：Authorization: Bearer xxx */
        BEARER,
        /** Anthropic：x-api-key + anthropic-version */
        ANTHROPIC,
        /** Gemini：x-goog-api-key */
        GEMINI,
        /** Ollama / LM Studio：无需鉴权 */
        NONE
    }

    /** 模型信息，raw 保留原始节点方便取额外字段 */
    public record ModelInfo(String id, String ownedBy, Long created, Long contextLength, JsonNode raw) {

        /** 厂商前缀，如 "openai/gpt-4o" 的 "openai"；没有则为空串 */
        public String vendor() {
            int i = id.indexOf('/');
            return i < 0 ? "" : id.substring(0, i);
        }
    }

    public static class ModelListException extends RuntimeException {
        private final int status;
        private final String body;

        public ModelListException(String message, int status, String body) {
            super(message);
            this.status = status;
            this.body = body;
        }

        public int status() { return status; }

        public String body() { return body; }
    }

    private ModelListClient() {}

    /** 默认：OpenAI 协议、15s 超时 */
    public static List<ModelInfo> list(String baseUrl, String apiKey) {
        return list(baseUrl, apiKey, AuthStyle.BEARER, Duration.ofSeconds(15));
    }

    /**
     * 拉取模型列表。会按需尝试 {@code /models}、{@code /v1/models} 等候选路径。
     *
     * @param baseUrl 厂商 base url，可带或不带版本段（/v1、/v4、/compatible-mode/v1 …）
     * @param apiKey  可为 null（本地模型）
     */
    public static List<ModelInfo> list(String baseUrl, String apiKey, AuthStyle style, Duration timeout) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl 不能为空");
        }
        String base = normalizeBase(baseUrl);
        List<String> candidates = candidates(base, style);
        List<String> failures = new ArrayList<>();

        for (String url : candidates) {
            HttpRequest request = buildRequest(url, apiKey, style, timeout);
            try {
                HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
                int code = response.statusCode();

                if (code == 200) {
                    return parse(response.body());
                }
                if (code == 404 || code == 405) {           // 这个路径不存在，换下一个
                    failures.add(url + " -> " + code);
                    continue;
                }
                // 401/403/429/5xx：换路径也没用，直接抛
                throw new ModelListException(
                        "查询模型列表失败: HTTP " + code + " @ " + url, code, response.body());
            } catch (IOException e) {
                failures.add(url + " -> " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ModelListException("查询模型列表被中断 @ " + url, -1, null);
            }
        }
        throw new ModelListException("所有候选路径均失败: " + failures, -1, null);
    }

    // ---------------------------------------------------------------- 内部实现

    /** 去尾部斜杠；顺手补 scheme */
    private static String normalizeBase(String baseUrl) {
        String base = baseUrl.trim();
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            base = "https://" + base;
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private static List<String> candidates(String base, AuthStyle style) {
        if (style == AuthStyle.GEMINI) {
            return List.of(base + "/v1beta/models", base + "/v1/models");
        }
        // base 已带版本段（/v1、/v4、/openai/v1、/compatible-mode/v1 …）→ 只拼 /models
        if (hasVersionSegment(base)) {
            return List.of(base + "/models");
        }
        return List.of(base + "/v1/models", base + "/models");
    }

    private static boolean hasVersionSegment(String base) {
        String path = URI.create(base).getPath();
        if (path == null || path.isEmpty() || "/".equals(path)) {
            return false;
        }
        String last = path.substring(path.lastIndexOf('/') + 1);
        return last.matches("v\\d+[a-z0-9]*");          // v1 / v4 / v1beta
    }

    private static HttpRequest buildRequest(String url, String apiKey, AuthStyle style, Duration timeout) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET();

        if (apiKey != null && !apiKey.isBlank()) {
            switch (style) {
                case BEARER    -> builder.header("Authorization", "Bearer " + apiKey);
                case ANTHROPIC -> builder.header("x-api-key", apiKey)
                        .header("anthropic-version", "2023-06-01");
                case GEMINI    -> builder.header("x-goog-api-key", apiKey);
                case NONE      -> { }
            }
        }
        return builder.build();
    }

    /** 兼容 data[] / models[] / 顶层数组 三种结构 */
    private static List<ModelInfo> parse(String body) {
        JsonNode root;
        try {
            root = MAPPER.readTree(body);
        } catch (JsonProcessingException e) {
            throw new ModelListException("响应不是合法 JSON（可能是网关的 HTML 错误页）", 200, body);
        }

        JsonNode array = root.isArray() ? root : root.path("data");
        if (!array.isArray()) {
            array = root.path("models");            // Gemini / Ollama
        }
        if (!array.isArray()) {
            throw new ModelListException("无法识别的响应结构", 200, body);
        }

        List<ModelInfo> result = new ArrayList<>(array.size());
        for (JsonNode node : array) {
            String id = firstText(node, "id", "name", "model");
            if (id == null || id.isBlank()) {
                continue;
            }
            if (id.startsWith("models/")) {          // Gemini: models/gemini-2.0-flash
                id = id.substring("models/".length());
            }
            result.add(new ModelInfo(
                    id,
                    firstText(node, "owned_by", "ownedBy", "organization", "publisher"),
                    node.hasNonNull("created") ? node.get("created").asLong() : null,
                    node.hasNonNull("context_length") ? node.get("context_length").asLong() : null,
                    node));
        }

        // 去重 + 按 id 排序，返回不可变列表
        return result.stream()
                .collect(Collectors.toMap(ModelInfo::id, m -> m, (a, b) -> a, TreeMap::new))
                .values().stream().toList();
    }

    private static String firstText(JsonNode node, String... fields) {
        for (String f : fields) {
            JsonNode v = node.get(f);
            if (v != null && v.isTextual() && !v.asText().isBlank()) {
                return v.asText();
            }
        }
        return null;
    }
}