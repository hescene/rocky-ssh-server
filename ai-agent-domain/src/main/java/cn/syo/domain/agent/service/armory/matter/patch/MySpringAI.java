package cn.syo.domain.agent.service.armory.matter.patch;

import cn.syo.domain.agent.service.tool.ToolContextKeys;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.adk.models.BaseLlm;
import com.google.adk.models.BaseLlmConnection;
import com.google.adk.models.LlmRequest;
import com.google.adk.models.LlmResponse;
import com.google.adk.models.springai.MessageConverter;
import com.google.adk.models.springai.error.SpringAIErrorMapper;
import com.google.adk.models.springai.observability.SpringAIObservabilityHandler;
import com.google.adk.models.springai.properties.SpringAIProperties;
import com.google.genai.types.Content;
import com.google.genai.types.FinishReason;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.Part;
import io.reactivex.rxjava3.core.BackpressureStrategy;
import io.reactivex.rxjava3.core.Flowable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * @author syo
 * @description SpringAi和ADK补丁
 * @date 2026-10-22 14:55
 */
public class MySpringAI extends BaseLlm {

    private final ChatModel chatModel;
    private final StreamingChatModel streamingChatModel;
    private final ObjectMapper objectMapper;
    private final MessageConverter messageConverter;
    private final SpringAIObservabilityHandler observabilityHandler;

    public MySpringAI(ChatModel chatModel) {
        super(extractModelName(chatModel));
        this.chatModel = Objects.requireNonNull(chatModel, "chatModel cannot be null");
        this.streamingChatModel =
                (chatModel instanceof StreamingChatModel) ? (StreamingChatModel) chatModel : null;
        this.objectMapper = new ObjectMapper();
        this.messageConverter = new MyMessageConverter(objectMapper);
        this.observabilityHandler =
                new SpringAIObservabilityHandler(createDefaultObservabilityConfig());
    }

    public MySpringAI(ChatModel chatModel, String modelName) {
        super(Objects.requireNonNull(modelName, "model name cannot be null"));
        this.chatModel = Objects.requireNonNull(chatModel, "chatModel cannot be null");
        this.streamingChatModel =
                (chatModel instanceof StreamingChatModel) ? (StreamingChatModel) chatModel : null;
        this.objectMapper = new ObjectMapper();
        this.messageConverter = new MyMessageConverter(objectMapper);
        this.observabilityHandler =
                new SpringAIObservabilityHandler(createDefaultObservabilityConfig());
    }

    public MySpringAI(StreamingChatModel streamingChatModel) {
        super(extractModelName(streamingChatModel));
        this.chatModel =
                (streamingChatModel instanceof ChatModel) ? (ChatModel) streamingChatModel : null;
        this.streamingChatModel =
                Objects.requireNonNull(streamingChatModel, "streamingChatModel cannot be null");
        this.objectMapper = new ObjectMapper();
        this.messageConverter = new MyMessageConverter(objectMapper);
        this.observabilityHandler =
                new SpringAIObservabilityHandler(createDefaultObservabilityConfig());
    }

    public MySpringAI(StreamingChatModel streamingChatModel, String modelName) {
        super(Objects.requireNonNull(modelName, "model name cannot be null"));
        this.chatModel =
                (streamingChatModel instanceof ChatModel) ? (ChatModel) streamingChatModel : null;
        this.streamingChatModel =
                Objects.requireNonNull(streamingChatModel, "streamingChatModel cannot be null");
        this.objectMapper = new ObjectMapper();
        this.messageConverter = new MyMessageConverter(objectMapper);
        this.observabilityHandler =
                new SpringAIObservabilityHandler(createDefaultObservabilityConfig());
    }

    public MySpringAI(ChatModel chatModel, StreamingChatModel streamingChatModel, String modelName) {
        super(Objects.requireNonNull(modelName, "model name cannot be null"));
        this.chatModel = Objects.requireNonNull(chatModel, "chatModel cannot be null");
        this.streamingChatModel =
                Objects.requireNonNull(streamingChatModel, "streamingChatModel cannot be null");
        this.objectMapper = new ObjectMapper();
        this.messageConverter = new MyMessageConverter(objectMapper);
        this.observabilityHandler =
                new SpringAIObservabilityHandler(createDefaultObservabilityConfig());
    }

    public MySpringAI(
            ChatModel chatModel,
            StreamingChatModel streamingChatModel,
            String modelName,
            SpringAIProperties.Observability observabilityConfig) {
        super(Objects.requireNonNull(modelName, "model name cannot be null"));
        this.chatModel = Objects.requireNonNull(chatModel, "chatModel cannot be null");
        this.streamingChatModel =
                Objects.requireNonNull(streamingChatModel, "streamingChatModel cannot be null");
        this.objectMapper = new ObjectMapper();
        this.messageConverter = new MyMessageConverter(objectMapper);
        this.observabilityHandler =
                new SpringAIObservabilityHandler(
                        Objects.requireNonNull(observabilityConfig, "observabilityConfig cannot be null"));
    }

    public MySpringAI(
            ChatModel chatModel, String modelName, SpringAIProperties.Observability observabilityConfig) {
        super(Objects.requireNonNull(modelName, "model name cannot be null"));
        this.chatModel = Objects.requireNonNull(chatModel, "chatModel cannot be null");
        this.streamingChatModel =
                (chatModel instanceof StreamingChatModel) ? (StreamingChatModel) chatModel : null;
        this.objectMapper = new ObjectMapper();
        this.messageConverter = new MyMessageConverter(objectMapper);
        this.observabilityHandler =
                new SpringAIObservabilityHandler(
                        Objects.requireNonNull(observabilityConfig, "observabilityConfig cannot be null"));
    }

    public MySpringAI(
            StreamingChatModel streamingChatModel,
            String modelName,
            SpringAIProperties.Observability observabilityConfig) {
        super(Objects.requireNonNull(modelName, "model name cannot be null"));
        this.chatModel =
                (streamingChatModel instanceof ChatModel) ? (ChatModel) streamingChatModel : null;
        this.streamingChatModel =
                Objects.requireNonNull(streamingChatModel, "streamingChatModel cannot be null");
        this.objectMapper = new ObjectMapper();
        this.messageConverter = new MyMessageConverter(objectMapper);
        this.observabilityHandler =
                new SpringAIObservabilityHandler(
                        Objects.requireNonNull(observabilityConfig, "observabilityConfig cannot be null"));
    }

    @Override
    public Flowable<LlmResponse> generateContent(LlmRequest llmRequest, boolean stream) {
        if (stream) {
            if (this.streamingChatModel == null) {
                return Flowable.error(new IllegalStateException("StreamingChatModel is not configured"));
            }

            return generateStreamingContent(llmRequest);
        } else {
            if (this.chatModel == null) {
                return Flowable.error(new IllegalStateException("ChatModel is not configured"));
            }

            return generateContent(llmRequest);
        }
    }

    private Flowable<LlmResponse> generateContent(LlmRequest llmRequest) {
        SpringAIObservabilityHandler.RequestContext context =
                observabilityHandler.startRequest(model(), "chat");

        try {
            Prompt prompt = toPrompt(llmRequest);
            observabilityHandler.logRequest(prompt.toString(), model());

            ChatResponse chatResponse = chatModel.call(prompt);
            LlmResponse llmResponse = messageConverter.toLlmResponse(chatResponse);

            observabilityHandler.logResponse(extractTextFromResponse(llmResponse), model());

            // Extract token counts if available
            int totalTokens = extractTokenCount(chatResponse);
            int inputTokens = extractInputTokenCount(chatResponse);
            int outputTokens = extractOutputTokenCount(chatResponse);

            observabilityHandler.recordSuccess(context, totalTokens, inputTokens, outputTokens);
            return Flowable.just(llmResponse);
        } catch (Exception e) {
            observabilityHandler.recordError(context, e);
            SpringAIErrorMapper.MappedError mappedError = SpringAIErrorMapper.mapError(e);

            return Flowable.error(new RuntimeException(mappedError.getNormalizedMessage(), e));
        }
    }

    private Flowable<LlmResponse> generateStreamingContent(LlmRequest llmRequest) {
        SpringAIObservabilityHandler.RequestContext context =
                observabilityHandler.startRequest(model(), "streaming");

        return Flowable.create(
                emitter -> {
                    try {
                        Prompt prompt = toPrompt(llmRequest);
                        observabilityHandler.logRequest(prompt.toString(), model());

                        StringBuilder textAccumulator = new StringBuilder();
                        AtomicReference<String> finishReason = new AtomicReference<>();

                        Flux<ChatResponse> responseFlux = streamingChatModel.stream(prompt);

                        responseFlux
                                .doOnError(
                                        error -> {
                                            observabilityHandler.recordError(context, error);
                                            SpringAIErrorMapper.MappedError mappedError =
                                                    SpringAIErrorMapper.mapError(error);
                                            emitter.onError(
                                                    new RuntimeException(mappedError.getNormalizedMessage(), error));
                                        })
                                .subscribe(
                                        chatResponse -> {
                                            try {
                                                if (chatResponse.getResult() != null) {
                                                    String rawFinishReason = chatResponse.getResult()
                                                            .getMetadata()
                                                            .getFinishReason();
                                                    if (rawFinishReason != null && !rawFinishReason.isBlank()) {
                                                        finishReason.set(rawFinishReason);
                                                    }
                                                }

                                                LlmResponse llmResponse =
                                                        messageConverter.toLlmResponse(chatResponse, true);

                                                boolean toolPart = llmResponse.content()
                                                        .flatMap(Content::parts)
                                                        .map(parts -> parts.stream().anyMatch(part ->
                                                                part.functionCall().isPresent()
                                                                        || part.functionResponse().isPresent()))
                                                        .orElse(false);

                                                if (!toolPart) {
                                                    llmResponse.content()
                                                            .flatMap(Content::parts)
                                                            .ifPresent(parts -> parts.forEach(part ->
                                                                    part.text().ifPresent(textAccumulator::append)));
                                                }

                                                // 文本片段一律标记为 partial，最终结果由聚合事件代表
                                                emitter.onNext(llmResponse.toBuilder().partial(!toolPart).build());
                                            } catch (Exception e) {
                                                observabilityHandler.recordError(context, e);
                                                SpringAIErrorMapper.MappedError mappedError =
                                                        SpringAIErrorMapper.mapError(e);
                                                emitter.onError(
                                                        new RuntimeException(mappedError.getNormalizedMessage(), e));
                                            }
                                        },
                                        error -> {
                                            observabilityHandler.recordError(context, error);
                                            SpringAIErrorMapper.MappedError mappedError =
                                                    SpringAIErrorMapper.mapError(error);
                                            emitter.onError(
                                                    new RuntimeException(mappedError.getNormalizedMessage(), error));
                                        },
                                        () -> {
                                            // 聚合完整文本作为本轮最终响应，ADK 据此写入 outputKey 等状态
                                            if (textAccumulator.length() > 0) {
                                                LlmResponse.Builder finalResponse = LlmResponse.builder()
                                                        .content(Content.builder()
                                                                .role("model")
                                                                .parts(Part.fromText(textAccumulator.toString()))
                                                                .build())
                                                        .partial(false)
                                                        .turnComplete(true);
                                                FinishReason adkFinishReason = toAdkFinishReason(finishReason.get());
                                                if (adkFinishReason != null) {
                                                    finalResponse.finishReason(adkFinishReason);
                                                }
                                                emitter.onNext(finalResponse.build());
                                            }
                                            observabilityHandler.recordSuccess(context, 0, 0, 0);
                                            emitter.onComplete();
                                        });
                    } catch (Exception e) {
                        observabilityHandler.recordError(context, e);
                        SpringAIErrorMapper.MappedError mappedError = SpringAIErrorMapper.mapError(e);
                        emitter.onError(new RuntimeException(mappedError.getNormalizedMessage(), e));
                    }
                },
                BackpressureStrategy.BUFFER);
    }

    /**
     * 保留 ADK 生成的运行时 options，并把当前会话的工作目录与终端目标放进 ToolContext（Spring AI 2.0 不可变 mutate 模式）
     */
    private Prompt toPrompt(LlmRequest llmRequest) {
        Prompt prompt = messageConverter.toLlmPrompt(llmRequest);
        ChatOptions sourceOptions = prompt.getOptions();

        OpenAiChatOptions.Builder optionsBuilder;
        Map<String, Object> toolContext = new HashMap<>();
        if (sourceOptions instanceof OpenAiChatOptions openAiOptions) {
            optionsBuilder = openAiOptions.mutate();
            if (openAiOptions.getToolContext() != null) {
                toolContext.putAll(openAiOptions.getToolContext());
            }
        } else if (sourceOptions instanceof ToolCallingChatOptions toolCallingChatOptions) {
            optionsBuilder = OpenAiChatOptions.builder();
            optionsBuilder.combineWith(toolCallingChatOptions.mutate());
            if (toolCallingChatOptions.getToolCallbacks() != null) {
                optionsBuilder.toolCallbacks(new ArrayList<>(toolCallingChatOptions.getToolCallbacks()));
            }
            if (toolCallingChatOptions.getToolContext() != null) {
                toolContext.putAll(toolCallingChatOptions.getToolContext());
            }
        } else if (sourceOptions != null) {
            optionsBuilder = OpenAiChatOptions.builder();
            optionsBuilder.combineWith(sourceOptions.mutate());
        } else {
            optionsBuilder = OpenAiChatOptions.builder();
        }

        toolContext.put(WorkspaceRegistry.TOOL_CONTEXT_KEY, workspaceOf(llmRequest));
        // 客户端 id / ADK 会话 id 透传给工具，WebSocket 工具调用靠它找到目标客户端
        String clientId = labelOf(llmRequest, ToolContextKeys.LABEL_CLIENT_ID);
        if (clientId != null) {
            toolContext.put(ToolContextKeys.CLIENT_ID, clientId);
        }
        String sessionId = labelOf(llmRequest, ToolContextKeys.LABEL_SESSION_ID);
        if (sessionId != null) {
            toolContext.put(ToolContextKeys.SESSION_ID, sessionId);
        }
        toolContext.remove(ToolContextKeys.TURN_ID);
        String turnId = labelOf(llmRequest, ToolContextKeys.TURN_ID);
        if (turnId != null) toolContext.put(ToolContextKeys.TURN_ID, turnId);
        String sessionKey = labelOf(llmRequest, ToolContextKeys.LABEL_SESSION_KEY);
        if (sessionKey != null) {
            toolContext.put(ToolContextKeys.SESSION_KEY, sessionKey);
        } else {
            // 本轮未选择终端时，不能继承模型默认配置中的目标。
            toolContext.remove(ToolContextKeys.SESSION_KEY);
        }

        return new Prompt(prompt.getInstructions(), optionsBuilder.toolContext(toolContext).build());
    }

    private String workspaceOf(LlmRequest llmRequest) {
        String workDir = labelOf(llmRequest, WorkspaceRegistry.LABEL_KEY);
        return workDir == null ? WorkspaceRegistry.defaultRoot().toString() : workDir;
    }

    private static String labelOf(LlmRequest llmRequest, String key) {
        return llmRequest.config()
                .flatMap(GenerateContentConfig::labels)
                .map(labels -> labels.get(key))
                .filter(value -> value != null && !value.isBlank())
                .orElse(null);
    }

    private static FinishReason toAdkFinishReason(String rawFinishReason) {
        if (rawFinishReason == null || rawFinishReason.isBlank()) {
            return null;
        }
        return switch (rawFinishReason.toUpperCase(Locale.ROOT)) {
            case "STOP" -> new FinishReason(FinishReason.Known.STOP);
            case "LENGTH" -> new FinishReason(FinishReason.Known.MAX_TOKENS);
            case "CONTENT_FILTER" -> new FinishReason(FinishReason.Known.SAFETY);
            default -> new FinishReason(rawFinishReason);
        };
    }

    @Override
    public BaseLlmConnection connect(LlmRequest llmRequest) {
        throw new UnsupportedOperationException(
                "Live connection is not supported for Spring AI models.");
    }

    private static String extractModelName(Object model) {
        // Spring AI models may not always have a straightforward way to get model name
        // This is a fallback that can be overridden by providing explicit model name
        String className = model.getClass().getSimpleName();
        return className.toLowerCase().replace("chatmodel", "").replace("model", "");
    }

    private SpringAIProperties.Observability createDefaultObservabilityConfig() {
        SpringAIProperties.Observability config = new SpringAIProperties.Observability();
        config.setEnabled(true);
        config.setMetricsEnabled(true);
        config.setIncludeContent(false);
        return config;
    }

    private int extractTokenCount(ChatResponse chatResponse) {
        // Spring AI may include usage metadata in the response
        // This is a simplified implementation - actual token counts depend on provider
        try {
            if (chatResponse.getMetadata() != null && chatResponse.getMetadata().getUsage() != null) {
                return chatResponse.getMetadata().getUsage().getTotalTokens();
            }
        } catch (Exception e) {
            // Ignore errors in token extraction
        }
        return 0;
    }

    private int extractInputTokenCount(ChatResponse chatResponse) {
        try {
            if (chatResponse.getMetadata() != null && chatResponse.getMetadata().getUsage() != null) {
                return chatResponse.getMetadata().getUsage().getPromptTokens();
            }
        } catch (Exception e) {
            // Ignore errors in token extraction
        }
        return 0;
    }

    private int extractOutputTokenCount(ChatResponse chatResponse) {
        try {
            if (chatResponse.getMetadata() != null && chatResponse.getMetadata().getUsage() != null) {
                return chatResponse.getMetadata().getUsage().getCompletionTokens();
            }
        } catch (Exception e) {
            // Ignore errors in token extraction
        }
        return 0;
    }

    private String extractTextFromResponse(LlmResponse response) {
        if (response.content().isPresent() && response.content().get().parts().isPresent()) {
            return response.content().get().parts().get().stream()
                    .map(part -> part.text().orElse(""))
                    .filter(text -> text != null && !text.isEmpty())
                    .findFirst()
                    .orElse("");
        }
        return "";
    }
    
}
