package cn.syo.domain.common;

import cn.syo.types.exception.AppException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.IOException;
import java.net.Proxy;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 根据 baseUrl + apiKey 拉取提供商的模型列表。
 * 兼容 OpenAI 协议、Anthropic、Gemini、Ollama /api/tags 四种响应形状。
 * 所有请求均禁止 HTTP/HTTPS 重定向，并经由 ModelUrlPolicy 在连接期校验解析后的 IP（防 SSRF / DNS 重绑定）。
 */
public final class ModelListClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final OkHttpClient BASE_HTTP = new OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(Duration.ofSeconds(10))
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

    /** 默认：OpenAI 协议、15s 超时、默认严格地址策略 */
    public static List<ModelInfo> list(String baseUrl, String apiKey) {
        return list(baseUrl, apiKey, AuthStyle.BEARER, Duration.ofSeconds(15), ModelUrlPolicy.strict());
    }

    /** 兼容旧签名：使用默认严格地址策略 */
    public static List<ModelInfo> list(String baseUrl, String apiKey, AuthStyle style, Duration timeout) {
        return list(baseUrl, apiKey, style, timeout, ModelUrlPolicy.strict());
    }

    /**
     * 拉取模型列表。会按需尝试 {@code /models}、{@code /v1/models} 等候选路径。
     * 地址违反安全策略或发生 3xx 重定向时直接抛出 {@link AppException}，绝不降级吞掉。
     *
     * @param baseUrl 厂商 base url，可带或不带版本段（/v1、/v4、/compatible-mode/v1 …）
     * @param apiKey  可为 null（本地模型）
     */
    public static List<ModelInfo> list(
            String baseUrl,
            String apiKey,
            AuthStyle style,
            Duration timeout,
            ModelUrlPolicy policy) {
        ModelUrlPolicy effectivePolicy = policy == null ? ModelUrlPolicy.strict() : policy;
        Duration effectiveTimeout = timeout == null ? Duration.ofSeconds(15) : timeout;
        String base = effectivePolicy.validateAndNormalize(baseUrl);
        List<String> candidates = candidates(base, style);
        List<String> failures = new ArrayList<>();

        OkHttpClient.Builder clientBuilder = BASE_HTTP.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .dns(effectivePolicy::resolveAndValidateForConnect)
                .callTimeout(effectiveTimeout)
                .readTimeout(effectiveTimeout)
                .writeTimeout(effectiveTimeout);
        if (!effectivePolicy.isAllowSystemProxy()) {
            clientBuilder.proxy(Proxy.NO_PROXY);
        }
        OkHttpClient client = clientBuilder.build();

        for (String url : candidates) {
            Request request = buildRequest(url, apiKey, style);
            try (Response response = client.newCall(request).execute()) {
                int code = response.code();
                if (code >= 300 && code < 400) {
                    ModelUrlPolicy.rejectRedirect(code);
                }

                ResponseBody responseBody = response.body();
                String body = responseBody != null ? responseBody.string() : "";

                if (code == 200) {
                    return parse(body);
                }
                if (code == 404 || code == 405) {           // 这个路径不存在，换下一个
                    failures.add(url + " -> " + code);
                    continue;
                }
                // 401/403/429/5xx：换路径也没用，直接抛
                throw new ModelListException(
                        "查询模型列表失败: HTTP " + code + " @ " + url, code, body);
            } catch (ModelUrlPolicy.DisallowedHostException e) {
                throw e.policyException();
            } catch (IOException e) {
                failures.add(url + " -> " + e.getMessage());
            }
        }
        throw new ModelListException("所有候选路径均失败: " + failures, -1, null);
    }

    // ---------------------------------------------------------------- 内部实现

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

    private static Request buildRequest(String url, String apiKey, AuthStyle style) {
        Objects.requireNonNull(style, "style 不能为 null");
        Request.Builder builder = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get();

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
