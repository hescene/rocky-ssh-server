package cn.syo.domain.agent.service.chat;

import cn.syo.domain.agent.model.entity.ChatCommandEntity;
import cn.syo.domain.agent.model.entity.ChatResultEntity;
import cn.syo.domain.agent.model.entity.StreamChatResultEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.model.valobj.UserSessionVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.IChatService;
import cn.syo.domain.agent.service.armory.factory.DefaultArmoryFactory;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import com.google.adk.agents.RunConfig;
import com.google.adk.events.Event;
import com.google.adk.runner.Runner;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import io.jsonwebtoken.lang.Collections;
import io.reactivex.rxjava3.core.Flowable;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class ChatService implements IChatService {

    @Resource
    AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    private DefaultArmoryFactory defaultArmoryFactory;

    @Resource
    private WorkspaceRegistry workspaceRegistry;

    // 每个app-agent-user对应一系列的session，每个session按照sessionId ： Session存储
    final private Map<UserSessionVO, Map<String, Session>> sessions = new ConcurrentHashMap<>();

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
                AiAgentRegisterVO registeredAiAgent = defaultArmoryFactory.getRegisteredAiAgent(appId, agentId);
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
                AiAgentRegisterVO registeredAiAgent = defaultArmoryFactory.getRegisteredAiAgent(appId, agentId);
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
    public Session getSession(UserSessionVO userSession, String sessionId) {
        Map<String, Session> specificSessions = sessions.getOrDefault(userSession, null);
        return specificSessions != null ? specificSessions.getOrDefault(sessionId, null) : null;
    }

    @Override
    public Session getOneSession(UserSessionVO userSession) {
        Map<String, Session> specificSessions = sessions.getOrDefault(userSession, null);

        if (specificSessions != null) {
            Set<String> keys = specificSessions.keySet();
            if (Collections.isEmpty(keys)) {
                return null;
            }

            return specificSessions.get(keys.iterator().next());
        }

        return null;
    }

    @Override
    public List<Session> getUserSessions(UserSessionVO userSession) {
        Map<String, Session> specificSessions = sessions.getOrDefault(userSession, null);
        if (specificSessions == null || specificSessions.isEmpty()) {
            return null;
        }
        return specificSessions.values().stream().toList();
    }

    @Override
    public Session createSession(UserSessionVO userSession) throws Exception {
        String appId = userSession.getAgentAppId();
        String agentId = userSession.getAgentId();
        String userId = userSession.getUserId();

        AiAgentRegisterVO aiAgentRegisterVO = defaultArmoryFactory.getRegisteredAiAgent(appId, agentId);

        if (null == aiAgentRegisterVO) {
            throw new Exception("❌ 找不到对应App或Agent!");
        }

        String appName = aiAgentRegisterVO.getAppName();
        Runner runner =aiAgentRegisterVO.getRunner();

        Session session = runner.sessionService().createSession(appName, userId)
                .blockingGet();

        sessions.putIfAbsent(userSession, new HashMap<>());
        sessions.get(userSession).put(session.id(), session);
        return session;
    }

    @Override
    public ChatResultEntity chatWithNewSession(String appId, String agentId, String userId, String message) {

        try {
            Session session = createSession(UserSessionVO.builder()
                    .agentAppId(appId)
                    .agentId(agentId)
                    .userId(userId)
                    .build());
            String sessionId = session.id();
            return chatWithSpecificSession(appId, agentId, userId, sessionId, message);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public ChatResultEntity chatWithSpecificSession(String appId, String agentId, String userId, String sessionId, String message) {

        AiAgentRegisterVO registeredAiAgent = defaultArmoryFactory.getRegisteredAiAgent(appId, agentId);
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
            Session session = createSession(UserSessionVO.builder()
                    .agentAppId(appId)
                    .agentId(agentId)
                    .userId(userId)
                    .build());
            String sessionId = session.id();
            return streamChatWithSpecificSession(appId, agentId, userId, sessionId, message);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public StreamChatResultEntity streamChatWithSpecificSession(String appId, String agentId, String userId, String sessionId, String message) {
        AiAgentRegisterVO registeredAiAgent = defaultArmoryFactory.getRegisteredAiAgent(appId, agentId);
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
                .appId(appId)
                .agentId(agentId)
                .sessionId(sessionId)
                .userId(userId)
                .event(eventFlowable)
                .build();
    }

    @Override
    public ChatResultEntity chatWithNewSession(ChatCommandEntity chatCommandEntity) {
        try {
            String appId = chatCommandEntity.getAgentAppId();
            String agentId = chatCommandEntity.getAgentId();
            String userId = chatCommandEntity.getUserId();
            Session session = createSession(UserSessionVO.builder()
                    .agentAppId(appId)
                    .agentId(agentId)
                    .userId(userId)
                    .build());
            String sessionId = session.id();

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
        String userId = chatCommandEntity.getUserId();
        String sessionId = chatCommandEntity.getSessionId();

        AiAgentRegisterVO aiAgentRegisterVO = defaultArmoryFactory.getRegisteredAiAgent(appId, agentId);

        if (null == aiAgentRegisterVO) {
            throw new RuntimeException("❌ 聊天失败, 失败原因: 未注册" + appId + "-" +  agentId);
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
            runner.runAsync(chatCommandEntity.getUserId(), chatCommandEntity.getSessionId(), content)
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
            String userId = chatCommandEntity.getUserId();
            Session session = createSession(UserSessionVO.builder()
                    .agentAppId(appId)
                    .agentId(agentId)
                    .userId(userId)
                    .build());
            String sessionId = session.id();
            chatCommandEntity.setSessionId(sessionId);
            return streamChatWithSpecificSession(chatCommandEntity);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public StreamChatResultEntity streamChatWithSpecificSession(ChatCommandEntity chatCommandEntity) {
        String appId = chatCommandEntity.getAgentAppId();
        String agentId = chatCommandEntity.getAgentId();
        String userId = chatCommandEntity.getUserId();
        String sessionId = chatCommandEntity.getSessionId();

        AiAgentRegisterVO aiAgentRegisterVO = defaultArmoryFactory.getRegisteredAiAgent(appId, agentId);

        if (null == aiAgentRegisterVO) {
            throw new RuntimeException("❌ 聊天失败, 失败原因: 未注册" + appId + "-" +  agentId);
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
        RunConfig runConfig = RunConfig.builder()
                .setStreamingMode(RunConfig.StreamingMode.SSE)
                .build();
        Flowable<Event> events = withTurnTracking(runner, chatCommandEntity.getSessionId(), () ->
                runner.runAsync(chatCommandEntity.getUserId(), chatCommandEntity.getSessionId(), content, runConfig));

        return StreamChatResultEntity.builder()
                .appId(appId)
                .agentId(agentId)
                .sessionId(sessionId)
                .userId(userId)
                .event(events)
                .build();
    }

    /**
     * 包装一轮执行：开始前记录基线，出错回滚，结束清理。
     */
    private Flowable<Event> withTurnTracking(Runner runner, String sessionId,
                                             java.util.function.Supplier<Flowable<Event>> source) {
        DropPartialSessionService tracker = asTracker(runner);
        if (tracker == null) {
            return Flowable.defer(source::get);
        }
        return Flowable.defer(() -> {
            tracker.beginTurn(sessionId);
            return source.get()
                    .doOnError(error -> tracker.rollbackTurn(sessionId))
                    .doFinally(() -> tracker.endTurn(sessionId));
        });
    }

    private DropPartialSessionService asTracker(Runner runner) {
        return runner.sessionService() instanceof DropPartialSessionService tracker ? tracker : null;
    }
}