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
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * @author syo
 * @description SpringAi和ADK补丁
 * @date 2026-10-22 14:55
 */
public class MySpringAI extends BaseLlm {

    private static final String REASONING_CONTENT_KEY = "reasoningContent";
    private static final int MAX_TOOL_CALL_ROUNDS = 20;

    private final ChatModel chatModel;
    private final StreamingChatModel streamingChatModel;
    private final ObjectMapper objectMapper;
    private final MessageConverter messageConverter;
    private final SpringAIObservabilityHandler observabilityHandler;
    private final ToolCallingManager toolCallingManager = ToolCallingManager.builder().build();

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
        String activeModel = effectiveModel(llmRequest);
        SpringAIObservabilityHandler.RequestContext context =
                observabilityHandler.startRequest(activeModel, "chat");

        try {
            Prompt prompt = toPrompt(llmRequest);
            observabilityHandler.logRequest(prompt.toString(), activeModel);

            ChatResponse chatResponse = callWithToolExecution(prompt);
            LlmResponse llmResponse = messageConverter.toLlmResponse(chatResponse);

            observabilityHandler.logResponse(extractTextFromResponse(llmResponse), activeModel);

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
        String activeModel = effectiveModel(llmRequest);
        SpringAIObservabilityHandler.RequestContext context =
                observabilityHandler.startRequest(activeModel, "streaming");

        return Flowable.create(
                emitter -> {
                    try {
                        Prompt prompt = toPrompt(llmRequest);
                        observabilityHandler.logRequest(prompt.toString(), activeModel);

                        StringBuilder reasoningAccumulator = new StringBuilder();
                        StringBuilder textAccumulator = new StringBuilder();
                        Map<String, String> seenReasoning = new HashMap<>();
                        AtomicReference<String> finishReason = new AtomicReference<>();

                        Flux<ChatResponse> responseFlux = streamWithToolExecution(prompt, MAX_TOOL_CALL_ROUNDS);

                        Disposable subscription = responseFlux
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

                                                ChatResponse deltaResponse = reasoningDelta(chatResponse, seenReasoning);
                                                LlmResponse llmResponse =
                                                        messageConverter.toLlmResponse(deltaResponse, true);

                                                boolean toolPart = llmResponse.content()
                                                        .flatMap(Content::parts)
                                                        .map(parts -> parts.stream().anyMatch(part ->
                                                                part.functionCall().isPresent()
                                                                        || part.functionResponse().isPresent()))
                                                        .orElse(false);

                                                boolean hasParts = llmResponse.content()
                                                        .flatMap(Content::parts)
                                                        .map(parts -> !parts.isEmpty())
                                                        .orElse(false);

                                                if (!toolPart) {
                                                    llmResponse.content()
                                                            .flatMap(Content::parts)
                                                            .ifPresent(parts -> parts.forEach(part ->
                                                                    part.text().ifPresent(text -> {
                                                                        if (Boolean.TRUE.equals(part.thought().orElse(false))) {
                                                                            reasoningAccumulator.append(text);
                                                                        } else {
                                                                            textAccumulator.append(text);
                                                                        }
                                                                    })));
                                                }

                                                if (toolPart || hasParts) {
                                                    // 文本片段一律标记为 partial，最终结果由聚合事件代表
                                                    emitter.onNext(llmResponse.toBuilder().partial(!toolPart).build());
                                                }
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
                                            // 聚合完整文本与思考链作为本轮最终响应，ADK 据此写入 outputKey 等状态
                                            List<Part> finalParts = new ArrayList<>();
                                            if (reasoningAccumulator.length() > 0) {
                                                finalParts.add(Part.builder()
                                                        .text(reasoningAccumulator.toString())
                                                        .thought(true)
                                                        .build());
                                            }
                                            if (textAccumulator.length() > 0) {
                                                finalParts.add(Part.fromText(textAccumulator.toString()));
                                            }
                                            if (!finalParts.isEmpty()) {
                                                LlmResponse.Builder finalResponse = LlmResponse.builder()
                                                        .content(Content.builder()
                                                                .role("model")
                                                                .parts(finalParts)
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
                        emitter.setCancellable(subscription::dispose);
                    } catch (Exception e) {
                        observabilityHandler.recordError(context, e);
                        SpringAIErrorMapper.MappedError mappedError = SpringAIErrorMapper.mapError(e);
                        emitter.onError(new RuntimeException(mappedError.getNormalizedMessage(), e));
                    }
                },
                BackpressureStrategy.BUFFER);
    }

    /**
     * 保留模型默认 options 与 ADK 生成的运行时 options，并把当前会话的工作目录与终端目标放进 ToolContext（Spring AI 2.0 不可变 mutate 模式）
     */
    private Prompt toPrompt(LlmRequest llmRequest) {
        ChatOptions defaultOptions = resolveDefaultOptions();
        Prompt prompt = messageConverter.toLlmPrompt(llmRequest, defaultOptions);
        ChatOptions sourceOptions = prompt.getOptions();

        OpenAiChatOptions.Builder optionsBuilder;
        Map<String, Object> toolContext = new HashMap<>();
        if (sourceOptions instanceof OpenAiChatOptions openAiOptions) {
            optionsBuilder = openAiOptions.mutate();
            if (openAiOptions.getToolContext() != null) {
                toolContext.putAll(openAiOptions.getToolContext());
            }
        } else {
            if (defaultOptions instanceof OpenAiChatOptions defaultOpenAiOptions) {
                optionsBuilder = defaultOpenAiOptions.mutate();
                if (defaultOpenAiOptions.getToolContext() != null) {
                    toolContext.putAll(defaultOpenAiOptions.getToolContext());
                }
            } else {
                optionsBuilder = OpenAiChatOptions.builder();
                if (defaultOptions != null) {
                    optionsBuilder.combineWith(defaultOptions.mutate());
                    if (defaultOptions instanceof ToolCallingChatOptions defaultToolOptions
                            && defaultToolOptions.getToolContext() != null) {
                        toolContext.putAll(defaultToolOptions.getToolContext());
                    }
                }
            }

            if (sourceOptions instanceof ToolCallingChatOptions toolCallingChatOptions) {
                optionsBuilder.combineWith(toolCallingChatOptions.mutate());
                if (toolCallingChatOptions.getToolContext() != null) {
                    toolContext.putAll(toolCallingChatOptions.getToolContext());
                }
            } else if (sourceOptions != null) {
                optionsBuilder.combineWith(sourceOptions.mutate());
            }
        }

        // 单 Runner 按轮选模型：仅在显式指定本轮模型时覆盖 options.model，未指定时保留模型默认配置
        String requestedModel = labelOf(llmRequest, ToolContextKeys.LABEL_MODEL_ID);
        if (requestedModel != null) {
            optionsBuilder.model(requestedModel);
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

        return new Prompt(
                prompt.getInstructions(),
                optionsBuilder.toolContext((Map<String, Object>) null).toolContext(toolContext).build());
    }

    /**
     * Spring AI 2.0 OpenAiChatModel 不再内置自动工具执行循环；这里由 ToolCallingManager 承接本模型装配的 Spring AI 工具。
     */
    private ChatResponse callWithToolExecution(Prompt initialPrompt) {
        Prompt currentPrompt = initialPrompt;
        ChatResponse response = chatModel.call(currentPrompt);
        int rounds = 0;
        while (canExecuteToolCalls(currentPrompt, response)) {
            if (rounds >= MAX_TOOL_CALL_ROUNDS) {
                throw new IllegalStateException("工具调用轮次超过上限（" + MAX_TOOL_CALL_ROUNDS + "）");
            }
            rounds++;
            ToolExecutionResult result = toolCallingManager.executeToolCalls(currentPrompt, response);
            if (result.returnDirect()) {
                return ChatResponse.builder()
                        .from(response)
                        .generations(ToolExecutionResult.buildGenerations(result))
                        .build();
            }
            currentPrompt = new Prompt(result.conversationHistory(), currentPrompt.getOptions());
            response = chatModel.call(currentPrompt);
        }
        return response;
    }

    /**
     * 流式场景下拦截本模型装配的 Spring AI tool_calls，在弹性线程执行工具后继续流式请求模型，避免 tool_calls 透传给 ADK 导致 Tool not found 和会话历史悬空。
     */
    private Flux<ChatResponse> streamWithToolExecution(Prompt prompt, int remainingRounds) {
        return Flux.defer(() -> {
            AtomicReference<ChatResponse> pendingToolCall = new AtomicReference<>();
            Flux<ChatResponse> currentRound = streamingChatModel.stream(prompt)
                    .flatMap(response -> {
                        if (canExecuteToolCalls(prompt, response)) {
                            pendingToolCall.set(response);
                            return Flux.empty();
                        }
                        return Flux.just(response);
                    });

            Flux<ChatResponse> followUp = Flux.defer(() -> {
                ChatResponse toolCallResponse = pendingToolCall.get();
                if (toolCallResponse == null) {
                    return Flux.empty();
                }
                if (remainingRounds <= 0) {
                    return Flux.error(new IllegalStateException(
                            "工具调用轮次超过上限（" + MAX_TOOL_CALL_ROUNDS + "）"));
                }
                return Mono.fromCallable(() -> toolCallingManager.executeToolCalls(prompt, toolCallResponse))
                        .subscribeOn(Schedulers.boundedElastic())
                        .flatMapMany(result -> {
                            if (result.returnDirect()) {
                                return Flux.just(ChatResponse.builder()
                                        .from(toolCallResponse)
                                        .generations(ToolExecutionResult.buildGenerations(result))
                                        .build());
                            }
                            Prompt nextPrompt = new Prompt(result.conversationHistory(), prompt.getOptions());
                            return streamWithToolExecution(nextPrompt, remainingRounds - 1);
                        });
            });

            return currentRound.concatWith(followUp);
        });
    }

    /**
     * 仅当响应包含工具调用且这些工具全部注册在当前 Prompt 的 Spring AI toolCallbacks 中时，才由本层拦截执行。
     */
    private static boolean canExecuteToolCalls(Prompt prompt, ChatResponse response) {
        if (response == null || !response.hasToolCalls()) {
            return false;
        }
        if (!(prompt.getOptions() instanceof ToolCallingChatOptions toolOptions)) {
            return false;
        }
        List<ToolCallback> callbacks = toolOptions.getToolCallbacks();
        if (callbacks == null || callbacks.isEmpty()) {
            return false;
        }
        Set<String> registeredNames = new HashSet<>(callbacks.size());
        for (ToolCallback callback : callbacks) {
            if (callback != null && callback.getToolDefinition() != null) {
                registeredNames.add(callback.getToolDefinition().name());
            }
        }
        boolean foundToolCall = false;
        for (Generation generation : response.getResults()) {
            AssistantMessage output = generation.getOutput();
            if (output == null || !output.hasToolCalls()) {
                continue;
            }
            for (AssistantMessage.ToolCall call : output.getToolCalls()) {
                foundToolCall = true;
                if (!registeredNames.contains(call.name())) {
                    return false;
                }
            }
        }
        return foundToolCall;
    }

    /**
     * Spring AI 2.0 OpenAI 流式响应会在 metadata 中累积 reasoningContent，这里按 choice 裁剪成增量，避免重复下发和重复聚合。
     */
    private static ChatResponse reasoningDelta(ChatResponse response, Map<String, String> seenReasoning) {
        if (response == null || response.getResults() == null || response.getResults().isEmpty()) {
            return response;
        }
        List<Generation> generations = new ArrayList<>(response.getResults().size());
        boolean modified = false;
        for (Generation generation : response.getResults()) {
            AssistantMessage message = generation.getOutput();
            Map<String, Object> metadata = message == null ? null : message.getMetadata();
            if (metadata != null && metadata.get(REASONING_CONTENT_KEY) instanceof String current) {
                Object id = metadata.get("id");
                Object index = metadata.get("index");
                String key = (id instanceof String s ? s : "") + ":" + (index instanceof Number n ? n : 0);
                String previous = seenReasoning.getOrDefault(key, "");
                String delta = current.startsWith(previous) ? current.substring(previous.length()) : current;
                seenReasoning.put(key, current);
                Map<String, Object> properties = new LinkedHashMap<>(metadata);
                properties.put(REASONING_CONTENT_KEY, delta);
                generations.add(new Generation(
                        message.mutate().properties(properties).build(),
                        generation.getMetadata()));
                modified = true;
            } else {
                generations.add(generation);
            }
        }
        return modified ? new ChatResponse(generations, response.getMetadata()) : response;
    }

    private ChatOptions resolveDefaultOptions() {
        ChatModel target = this.chatModel != null
                ? this.chatModel
                : (this.streamingChatModel instanceof ChatModel model ? model : null);
        if (target == null) {
            return null;
        }
        ChatOptions options = target.getOptions();
        return options != null ? options : target.getDefaultOptions();
    }

    private String effectiveModel(LlmRequest llmRequest) {
        String requestedModel = labelOf(llmRequest, ToolContextKeys.LABEL_MODEL_ID);
        return requestedModel != null ? requestedModel : model();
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
