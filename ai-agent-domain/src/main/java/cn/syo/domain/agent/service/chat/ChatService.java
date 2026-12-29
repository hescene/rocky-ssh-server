package cn.syo.domain.agent.service.chat;

import cn.syo.domain.agent.model.entity.ChatCommandEntity;
import cn.syo.domain.agent.model.entity.ChatResultEntity;
import cn.syo.domain.agent.model.entity.StreamChatResultEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.model.valobj.ClientSessionVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.repository.IClientSessionsRepository;
import cn.syo.domain.agent.service.IChatService;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import cn.syo.domain.agent.service.tool.ToolContextKeys;
import com.google.adk.agents.RunConfig;
import com.google.adk.events.Event;
import com.google.adk.runner.Runner;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import io.jsonwebtoken.lang.Collections;
import io.reactivex.rxjava3.core.Flowable;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.*;

@Slf4j
@Service
public class ChatService implements IChatService {

    @Resource
    private AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    private DefaultArmoryFactory defaultArmoryFactory;

    @Resource
    private WorkspaceRegistry workspaceRegistry;

    @Resource
    private IClientSessionsRepository clientSessionsRepository;

    @Override
    public List<String> queryAllAppId() {
        return aiAgentAutoConfigProperty.getTables().values().stream().map(x -> x.getAgentApp().getId()).toList();
    }

    @Override
    public List<String> queryAppAllRegisteredAgentId(String appId) throws Exception {
        // 1. 先获取配置
        AiAgentConfigTableVO aiAgentConfigTableVO = aiAgentAutoConfigProperty.getTables().get(appId);
        List<AiAgentConfigTableVO.AgentModule.Agent> agents = aiAgentConfigTableVO.getAgentModule().getAgents();
        List<AiAgentConfigTableVO.AgentModule.AgentWorkflow> agentWorkflows = aiAgentConfigTableVO.getAgentModule().getAgentWorkflows();

        if (Collections.isEmpty(agents) && Collections.isEmpty(agentWorkflows)) {
            throw new Exception("❌ 获取不到该App的Agent!");
        }

        ArrayList<String> agentIdList = new ArrayList<>();
        if (!Collections.isEmpty(agents)) {
            for (var agent : agents) {
                String agentId = agent.getAgentId();
                AiAgentRegisterVO registeredAiAgent = defaultArmoryFactory.getRegisteredAiAgent(appId + "-" + agentId);
                if (registeredAiAgent == null) {
                    log.warn("⚠️ appId为{}中对应agentId为{}的Agent可能未成功装配!", appId, agentId);
                    continue;
                }
                agentIdList.add(agentId);

            }
        }

        if (!Collections.isEmpty(agentWorkflows)) {
            for (var agentWorkflow : agentWorkflows) {
                String agentId = agentWorkflow.getAgentId();
                AiAgentRegisterVO registeredAiAgent = defaultArmoryFactory.getRegisteredAiAgent(appId + "-" + agentId);
                if (registeredAiAgent == null) {
                    log.warn("⚠️ appId为{}中对应agentId为{}的Agent可能未成功装配!", appId, agentId);
                    continue;
                }
                agentIdList.add(agentId);
            }
        }

        return agentIdList;
    }

    @Override
    public List<Session> getClientSessions(ClientSessionVO clientSession) {
        return clientSessionsRepository.getClientSessionsInfo(clientSession.getAppId(), clientSession.getClientId());
    }

    @Override
    public boolean removeClientSession(String appId, String agentId, String clientId, String sessionId) {
        return clientSessionsRepository.removeClientSession(appId + "-" + agentId, clientId, sessionId);
    }

    @Override
    public String createSession(ClientSessionVO userSession) throws Exception {
        String appId = userSession.getAppId();
        String clientId = userSession.getClientId();
        return clientSessionsRepository.generateSession(appId, clientId);
    }

    private String runnerName(String appId, String agentId) {
        var registration = defaultArmoryFactory.getRegisteredAiAgent(appId + "-" + agentId);
        if (registration == null) throw new IllegalArgumentException("未注册的智能体");
        return registration.getAppName();
    }

    @Override
    public ChatResultEntity chatWithNewSession(String appId, String agentId, String clientId, String message) {

        try {
            String sessionId = createSession(ClientSessionVO.builder()
                    .appId(runnerName(appId, agentId))
                    .clientId(clientId)
                    .build());
            return chatWithSpecificSession(appId, agentId, clientId, sessionId, message);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public ChatResultEntity chatWithSpecificSession(String appId, String agentId, String userId, String sessionId, String message) {

        AiAgentRegisterVO registeredAiAgent = defaultArmoryFactory.getRegisteredAiAgent(appId + "-" + agentId);
        if (null == registeredAiAgent) {
            throw new RuntimeException("❌ 聊天失败, 失败原因: 未注册" + appId + "-" +  agentId);
        }

        Runner runner = registeredAiAgent.getRunner();
        DropPartialSessionService tracker = asTracker(runner);
        if (tracker != null) {
            tracker.beginTurn(sessionId);
        }

        ArrayList<String> outputs = new ArrayList<>();
        try {
            runner.runAsync(userId, sessionId, Content.fromParts(Part.fromText(message)))
                    .blockingForEach(x -> outputs.add(x.stringifyContent()));
            if (tracker != null) {
                tracker.endTurn(sessionId);
            }
        } catch (Exception e) {
            if (tracker != null) {
                tracker.rollbackTurn(sessionId);
            }
            throw e;
        }

        return ChatResultEntity.builder()
                .appId(appId)
                .agentId(agentId)
                .userId(userId)
                .sessionId(sessionId)
                .outputs(outputs)
                .build();
    }

    @Override
    public StreamChatResultEntity streamChatWithNewSession(String appId, String agentId, String userId, String message) {
        try {
            String sessionId = createSession(ClientSessionVO.builder().appId(runnerName(appId, agentId)).clientId(userId).build());
            return streamChatWithSpecificSession(appId, agentId, userId, sessionId, message);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public StreamChatResultEntity streamChatWithSpecificSession(String appId, String agentId, String userId, String sessionId, String message) {
        AiAgentRegisterVO registeredAiAgent = defaultArmoryFactory.getRegisteredAiAgent(appId + "-" + agentId);
        if (null == registeredAiAgent) {
            throw new RuntimeException("❌ 聊天失败, 失败原因: 未注册" + appId + "-" +  agentId);
        }

        Runner runner = registeredAiAgent.getRunner();
        RunConfig runConfig = RunConfig.builder()
                .setStreamingMode(RunConfig.StreamingMode.SSE)
                .build();
        Flowable<Event> eventFlowable = withTurnTracking(runner, sessionId, () ->
                runner.runAsync(userId, sessionId, Content.fromParts(Part.fromText(message)), runConfig));
        return StreamChatResultEntity.builder()
                .sessionId(sessionId)
                .clientId(userId)
                .event(eventFlowable)
                .build();
    }

    @Override
    public ChatResultEntity chatWithNewSession(ChatCommandEntity chatCommandEntity) {
        try {
            String appId = chatCommandEntity.getAgentAppId();
            String agentId = chatCommandEntity.getAgentId();
            String clientId = chatCommandEntity.getClientId();
            String sessionId = createSession(ClientSessionVO.builder().appId(runnerName(appId, agentId)).clientId(clientId).build());

            chatCommandEntity.setSessionId(sessionId);
            return chatWithSpecificSession(chatCommandEntity);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public ChatResultEntity chatWithSpecificSession(ChatCommandEntity chatCommandEntity) {

        String appId = chatCommandEntity.getAgentAppId();
        String agentId = chatCommandEntity.getAgentId();
        String userId = chatCommandEntity.getClientId();
        String sessionId = chatCommandEntity.getSessionId();

        AiAgentRegisterVO aiAgentRegisterVO = defaultArmoryFactory.getRegisteredAiAgent(appId + "-" + agentId);

        if (null == aiAgentRegisterVO) {
            throw new RuntimeException("❌ 聊天失败, 失败原因: 未注册" + appId + "-" +  agentId);
        }

        if (clientSessionsRepository.getClientSession(userId, sessionId) == null) {
            throw new IllegalArgumentException("Session not found");
        }
        workspaceRegistry.set(sessionId, chatCommandEntity.getWorkDir());

        List<Part> parts = new ArrayList<>();
        List<ChatCommandEntity.Content.Text> texts = chatCommandEntity.getTextList();
        if (null != texts && !texts.isEmpty()) {
            for (ChatCommandEntity.Content.Text text : texts) {
                parts.add(Part.fromText(text.getMessage()));
            }
        }

        List<ChatCommandEntity.Content.File> files = chatCommandEntity.getFileList();
        if (null != files && !files.isEmpty()) {
            for (ChatCommandEntity.Content.File file : files) {
                parts.add(Part.fromUri(file.getFileUri(), file.getMimeType()));
            }
        }

        List<ChatCommandEntity.Content.InlineData> inlineDataList = chatCommandEntity.getInlineDataList();
        if (null != inlineDataList && !inlineDataList.isEmpty()) {
            for (ChatCommandEntity.Content.InlineData inlineData : inlineDataList) {
                parts.add(Part.fromBytes(inlineData.getBytes(), inlineData.getMimeType()));
            }
        }

        Content content = Content.builder().role("user").parts(parts).build();

        // 获取运行体
        Runner runner =aiAgentRegisterVO.getRunner();

        DropPartialSessionService tracker = asTracker(runner);
        if (tracker != null) {
            tracker.beginTurn(chatCommandEntity.getSessionId());
        }
        List<String> outputs = new ArrayList<>();
        try {
            runner.runAsync(chatCommandEntity.getClientId(), chatCommandEntity.getSessionId(), content)
                    .blockingForEach(event -> outputs.add(event.stringifyContent()));
            if (tracker != null) {
                tracker.endTurn(chatCommandEntity.getSessionId());
            }
        } catch (Exception e) {
            if (tracker != null) {
                tracker.rollbackTurn(chatCommandEntity.getSessionId());
            }
            throw e;
        }

        return ChatResultEntity.builder()
                .appId(appId)
                .agentId(agentId)
                .userId(userId)
                .sessionId(sessionId)
                .outputs(outputs)
                .build();
    }

    @Override
    public StreamChatResultEntity streamChatWithNewSession(ChatCommandEntity chatCommandEntity) {
        try {
            String appId = chatCommandEntity.getAgentAppId();
            String agentId = chatCommandEntity.getAgentId();
            String clientId = chatCommandEntity.getClientId();
            String sessionId = createSession(ClientSessionVO.builder().appId(runnerName(appId, agentId)).clientId(clientId).build());
            chatCommandEntity.setSessionId(sessionId);
            return streamChatWithSpecificSession(chatCommandEntity);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public StreamChatResultEntity streamChatWithSpecificSession(ChatCommandEntity chatCommandEntity) {

        // 1. 获取必要参数用于获取对应的Runner
        String appId = chatCommandEntity.getAgentAppId();
        String agentId = chatCommandEntity.getAgentId();
        String clientId = chatCommandEntity.getClientId();
        String sessionId = chatCommandEntity.getSessionId();

        // 2. 获取先前注册好的Runner
        AiAgentRegisterVO aiAgentRegisterVO = defaultArmoryFactory.getRegisteredAiAgent(appId + "-" + agentId);

        if (null == aiAgentRegisterVO) {
            throw new RuntimeException("❌ 聊天失败, 失败原因: 未注册" + appId + "-" +  agentId);
        }

        // 3. 设置session的工作空间
        if (clientSessionsRepository.getClientSession(clientId, sessionId) == null) {
            throw new IllegalArgumentException("Session not found");
        }
        workspaceRegistry.set(sessionId, chatCommandEntity.getWorkDir());

        // 4. 获取用户的消息
        List<Part> parts = new ArrayList<>();
        List<ChatCommandEntity.Content.Text> texts = chatCommandEntity.getTextList();
        if (null != texts && !texts.isEmpty()) {
            for (ChatCommandEntity.Content.Text text : texts) {
                parts.add(Part.fromText(text.getMessage()));
            }
        }

        List<ChatCommandEntity.Content.File> files = chatCommandEntity.getFileList();
        if (null != files && !files.isEmpty()) {
            for (ChatCommandEntity.Content.File file : files) {
                parts.add(Part.fromUri(file.getFileUri(), file.getMimeType()));
            }
        }

        List<ChatCommandEntity.Content.InlineData> inlineDataList = chatCommandEntity.getInlineDataList();
        if (null != inlineDataList && !inlineDataList.isEmpty()) {
            for (ChatCommandEntity.Content.InlineData inlineData : inlineDataList) {
                parts.add(Part.fromBytes(inlineData.getBytes(), inlineData.getMimeType()));
            }
        }

        Content content = Content.builder().role("user").parts(parts).build();

        // 5. 获取运行体
        Runner runner = aiAgentRegisterVO.getRunner();
        RunConfig runConfig = RunConfig.builder()
                .setStreamingMode(RunConfig.StreamingMode.SSE)
                .build();

        // 6. ADK 把 stateDelta 记录在此次调用的 user 事件上，隔离本轮终端、轮次 ID 与显式模型选择
        String targetSessionKey = chatCommandEntity.getSessionKey();
        Map<String, Object> turn = new HashMap<>();
        turn.put(ToolContextKeys.LABEL_SESSION_KEY, targetSessionKey == null ? "" : targetSessionKey.trim());
        turn.put(ToolContextKeys.TURN_ID, java.util.Objects.toString(chatCommandEntity.getTurnId(), ""));
        String requestedModel = chatCommandEntity.getModelId();
        if (requestedModel != null && !requestedModel.isBlank()) {
            turn.put(ToolContextKeys.MODEL_ID, requestedModel.trim());
        }

        // 7. 返回流式事件
        Flowable<Event> events = withTurnTracking(runner, sessionId, () ->
                runner.runAsync(clientId, sessionId, content, runConfig, turn));

        return StreamChatResultEntity.builder()
                .sessionId(sessionId)
                .clientId(clientId)
                .event(events)
                .build();
    }

    /**
     * 包装一轮执行：开始前记录基线，正常完成收尾，出错或取消（停止/断开 SSE）回滚未完成轮次。
     */
    private Flowable<Event> withTurnTracking(Runner runner,
                                             String sessionId,
                                             java.util.function.Supplier<Flowable<Event>> source) {
        return withTurnTracking(asTracker(runner), sessionId, source);
    }

    static Flowable<Event> withTurnTracking(DropPartialSessionService tracker,
                                            String sessionId,
                                            java.util.function.Supplier<Flowable<Event>> source) {
        if (tracker == null) {
            return Flowable.defer(source::get);
        }
        return Flowable.defer(() -> {
            tracker.beginTurn(sessionId);
            return Flowable.defer(source::get)
                    .doOnComplete(() -> tracker.endTurn(sessionId))
                    .doOnError(error -> tracker.rollbackTurn(sessionId))
                    .doOnCancel(() -> tracker.rollbackTurn(sessionId));
        });
    }

    private DropPartialSessionService asTracker(Runner runner) {
        return runner.sessionService() instanceof DropPartialSessionService tracker ? tracker : null;
    }
}
