package cn.syo.trigger.http;

import cn.syo.api.IAgentService;
import cn.syo.api.dto.req.UserChatReqDTO;
import cn.syo.api.dto.req.UserSessionDTO;
import cn.syo.api.dto.resp.AgentAppInfoDTO;
import cn.syo.api.dto.resp.AgentInfoDTO;
import cn.syo.api.dto.resp.DirectoryListingDTO;
import cn.syo.api.dto.resp.SessionInfoDTO;
import cn.syo.api.dto.resp.UserChatRespDTO;
import cn.syo.api.response.Response;
import cn.syo.domain.agent.model.entity.ChatCommandEntity;
import cn.syo.domain.agent.model.entity.ChatResultEntity;
import cn.syo.domain.agent.model.entity.StreamChatResultEntity;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.UserSessionVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.IChatService;
import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import cn.syo.domain.file.service.IFilesUploadService;
import cn.syo.types.enums.ResponseCode;
import com.google.adk.sessions.Session;
import io.jsonwebtoken.lang.Collections;
import io.netty.util.internal.StringUtil;
import io.reactivex.rxjava3.disposables.Disposable;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import javax.annotation.Resource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * @author syo
 * @description AgentService具体实现
 * @date 2026-10-23 13:09
 */
@Slf4j
@RestController
@RequestMapping("/ai-agent/api/v1/")
@CrossOrigin(origins = "*")
public class AgentServiceController implements IAgentService {

    private static final String PDF_MIME = "application/pdf";

    @Resource
    AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    IChatService chatService;

    @Resource
    IFilesUploadService filesUploadService;

    @RequestMapping(value = "query_all_agent_app_info", method = RequestMethod.GET)
    @Override
    public Response<List<AgentAppInfoDTO>> queryAllAgentAppInfo() {

        try {
            List<AgentAppInfoDTO> agentAppList = aiAgentAutoConfigProperty.getTables().values().stream().map(x -> AgentAppInfoDTO.builder()
                    .name(x.getAgentApp().getName())
                    .id(x.getAgentApp().getId())
                    .desc(x.getAgentApp().getDesc())
                    .build()).toList();
            return Response.<List<AgentAppInfoDTO>>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(agentAppList)
                    .build();
        } catch (Exception e) {
            log.error("❌ 查询智能体应用配置列表失败", e);
            return Response.<List<AgentAppInfoDTO>>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info(ResponseCode.UN_ERROR.getInfo())
                    .build();
        }
    }

    @RequestMapping(value = "query_app_agent_info", method = RequestMethod.GET)
    @Override
    public Response<List<AgentInfoDTO>> queryAppAgentInfo(@RequestParam String agentAppId) {

        try {
            List<String> agentIdList = chatService.queryAppAllRegisteredAgentId(agentAppId);

            List<AiAgentConfigTableVO.AgentModule.Agent> agents = aiAgentAutoConfigProperty.getTables().get(agentAppId).getAgentModule().getAgents();
            List<AiAgentConfigTableVO.AgentModule.AgentWorkflow> agentWorkflows = aiAgentAutoConfigProperty.getTables().get(agentAppId).getAgentModule().getAgentWorkflows();

            List<AgentInfoDTO> list1 = java.util.Collections.emptyList();
            if (!Collections.isEmpty(agents)) {
                list1 = agents.stream()
                        .filter(x -> agentIdList.contains(x.getAgentId()))
                        .map(x -> AgentInfoDTO.builder()
                                .agentAppId(agentAppId)
                                .agentId(x.getAgentId())
                                .agentName(x.getAgentName())
                                .agentDesc(x.getDesc())
                                .type("agent")
                                .build())
                        .toList();
            }

            List<AgentInfoDTO> list2 = java.util.Collections.emptyList();
            if (!Collections.isEmpty(agentWorkflows)) {
                list2 = agentWorkflows.stream()
                        .filter(x -> agentIdList.contains(x.getAgentId()))
                        .map(x -> AgentInfoDTO.builder()
                                .agentAppId(agentAppId)
                                .agentId(x.getAgentId())
                                .agentName(x.getAgentWorkflowName())
                                .agentDesc(x.getDesc())
                                .type("workflow")
                                .build())
                        .toList();
            }

            ArrayList<AgentInfoDTO> result = new ArrayList<>();
            result.addAll(list1);
            result.addAll(list2);
            return Response.<List<AgentInfoDTO>>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(result)
                    .build();
        } catch (Exception e) {
            log.error("❌ 查询智能体应用Agent配置列表失败", e);
            return Response.<List<AgentInfoDTO>>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info(ResponseCode.UN_ERROR.getInfo())
                    .build();
        }
    }

    @RequestMapping(value = "query_user_session", method = RequestMethod.POST)
    @Override
    public Response<List<SessionInfoDTO>> queryUserSession(@RequestBody UserSessionDTO userSessionDTO) {
        try {
            List<Session> userSessions = chatService.getUserSessions(UserSessionVO
                    .builder()
                    .agentAppId(userSessionDTO.getAppId())
                    .agentId(userSessionDTO.getAgentId())
                    .userId(userSessionDTO.getUserId()).build());
            List<SessionInfoDTO> result = java.util.Collections.emptyList();

            if (!Collections.isEmpty(userSessions)) {
                result = userSessions.stream()
                        .map(x -> SessionInfoDTO.builder()
                                .appId(userSessionDTO.getAppId())
                                .agentId(userSessionDTO.getAgentId())
                                .userId(userSessionDTO.getUserId())
                                .sessionId(x.id())
                                .lastUpdateTime(x.getLastUpdateTimeAsDouble())
                                .build())
                        .toList();
            }

            return Response.<List<SessionInfoDTO>>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(result)
                    .build();
        } catch (Exception e) {
            log.error("❌ 查询智能体应用Agent Session列表失败", e);
            return Response.<List<SessionInfoDTO>>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info(ResponseCode.UN_ERROR.getInfo())
                    .build();
        }
    }

    @RequestMapping(value = "query_directories", method = RequestMethod.GET)
    @Override
    public Response<DirectoryListingDTO> queryDirectories(@RequestParam(required = false) String path) {
        try {
            Path dir = WorkspaceRegistry.directoryOf(path);
            List<DirectoryListingDTO.Entry> entries = WorkspaceRegistry.listDirectories(path).stream()
                    .map(child -> DirectoryListingDTO.Entry.builder()
                            .name(child.getFileName().toString())
                            .path(child.toString())
                            .build())
                    .toList();
            return Response.<DirectoryListingDTO>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(DirectoryListingDTO.builder()
                            .path(dir.toString())
                            .parent(WorkspaceRegistry.parentOf(dir.toString()))
                            .entries(entries)
                            .build())
                    .build();
        } catch (Exception e) {
            log.error("❌ 查询目录失败: {}", path, e);
            return Response.<DirectoryListingDTO>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info(e.getMessage() == null ? ResponseCode.UN_ERROR.getInfo() : e.getMessage())
                    .build();
        }
    }

    @RequestMapping(value = "chat", method = RequestMethod.POST)
    @Override
    public Response<UserChatRespDTO> chat(@RequestBody UserChatReqDTO userSessionDTO) {

        try {
            // 1. 获取入参
            Boolean isStreamChat = userSessionDTO.getStream();
            String appId = userSessionDTO.getAppId();
            String agentId = userSessionDTO.getAgentId();
            String userId = userSessionDTO.getUserId();
            String sessionId = userSessionDTO.getSessionId();
            List<String> texts = userSessionDTO.getTexts();
            List<UserChatReqDTO.File> files = userSessionDTO.getFiles();
            String workDir = userSessionDTO.getWorkDir();

            UserChatRespDTO result = null;

            // 2. 非流式才允许
            if (!isStreamChat) {

                ChatCommandEntity chatCommandEntity = getChatCommandEntity(
                        files, appId, agentId, userId, sessionId, workDir, texts);

                // sessionId为空则创建新session进行对话
                ChatResultEntity chatResultEntity;
                if (StringUtil.isNullOrEmpty(sessionId)) {
                    chatResultEntity = chatService.chatWithNewSession(chatCommandEntity);
                } else {
                    chatResultEntity = chatService.chatWithSpecificSession(chatCommandEntity);
                }

                if (chatResultEntity != null) {
                    result = new UserChatRespDTO(appId, agentId, userId,
                            StringUtil.isNullOrEmpty(sessionId) ? chatResultEntity.getSessionId() : sessionId,
                            chatResultEntity.getOutputs());
                }
            }

            return Response.<UserChatRespDTO>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(result)
                    .build();
        } catch (Exception e) {
            log.error("❌ 用户对话失败", e);
            return Response.<UserChatRespDTO>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info(e.getMessage() == null ? ResponseCode.UN_ERROR.getInfo() : e.getMessage())
                    .build();
        }
    }

    @RequestMapping(value = "stream_chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE, method = RequestMethod.POST)
    @Override
    public ResponseEntity<SseEmitter> streamChat(@RequestBody UserChatReqDTO userSessionDTO) {
        Boolean isStreamChat = userSessionDTO.getStream();
        String appId = userSessionDTO.getAppId();
        String agentId = userSessionDTO.getAgentId();
        String userId = userSessionDTO.getUserId();
        String sessionId = userSessionDTO.getSessionId();
        List<String> texts = userSessionDTO.getTexts();
        List<UserChatReqDTO.File> files = userSessionDTO.getFiles();
        String workDir = userSessionDTO.getWorkDir();
        SseEmitter sseEmitter = new SseEmitter(0L);

        try {
            if (isStreamChat) {
                ChatCommandEntity chatCommandEntity = getChatCommandEntity(
                        files, appId, agentId, userId, sessionId, workDir, texts);

                StreamChatResultEntity streamChatResultEntity;
                if (StringUtil.isNullOrEmpty(sessionId)) {
                    streamChatResultEntity = chatService.streamChatWithNewSession(chatCommandEntity);
                } else {
                    streamChatResultEntity = chatService.streamChatWithSpecificSession(chatCommandEntity);
                }

                if (null != streamChatResultEntity) {
                    send(sseEmitter, event("start", Map.of("sessionId", streamChatResultEntity.getSessionId())));
                    AtomicBoolean streamedPartial = new AtomicBoolean(false);
                    AtomicReference<String> finishReason = new AtomicReference<>();
                    Disposable disposable = streamChatResultEntity.getEvent()
                            // 捕获模型真实的结束原因（STOP / MAX_TOKENS 等），供 done 事件透传
                            .doOnNext(e -> e.finishReason()
                                    .map(r -> r.toString().toLowerCase(Locale.ROOT))
                                    .filter(reason -> !reason.isBlank())
                                    .ifPresent(finishReason::set))
                            .filter(e -> e.content().isPresent())                  // 跳过空事件
                            .filter(e -> !e.stringifyContent().isEmpty())
                            // 已有增量时跳过最终聚合事件，避免整段内容重复下发
                            .filter(e -> e.partial().orElse(false) || !streamedPartial.get())
                            .doOnNext(e -> {
                                if (e.partial().orElse(false)) {
                                    streamedPartial.set(true);
                                }
                            })
                            .subscribe(
                                    e -> send(sseEmitter, event("delta", Map.of(
                                            "content", e.stringifyContent(),
                                            "author", e.author() == null ? "" : e.author()))),
                                    err -> {
                                        log.error("❌ 流式对话失败", err);
                                        completeWithErrorEvent(sseEmitter, err);
                                    },
                                    () -> {
                                        send(sseEmitter, event("done", Map.of("finishReason",
                                                finishReason.get() == null ? "stop" : finishReason.get())));
                                        sseEmitter.complete();
                                    });

                    // 客户端断开 / 超时 → 取消订阅，别让模型继续跑
                    sseEmitter.onCompletion(disposable::dispose);
                    sseEmitter.onTimeout(disposable::dispose);
                    sseEmitter.onError(e -> disposable.dispose());

                    return sseResponse(sseEmitter);
                }

                completeWithErrorEvent(sseEmitter, new RuntimeException("流式对话初始化失败"));
                return sseResponse(sseEmitter);
            }

            return ResponseEntity.ok().body(null);
        } catch (Exception e) {
            log.error("❌ 流式对话失败", e);
            completeWithErrorEvent(sseEmitter, e);
            return sseResponse(sseEmitter);
        }
    }

    private ResponseEntity<SseEmitter> sseResponse(SseEmitter emitter) {
        return ResponseEntity.ok()
                .header("Cache-Control", "no-cache")
                .header("X-Accel-Buffering", "no")       // nginx 别缓冲
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(emitter);
    }

    /**
     * 先下发 error 事件再正常结束 SSE；completeWithError 会让已提交的 text/event-stream
     * 响应走错误分发，客户端收不到流结束信号，会一直停在"正在执行"。
     */
    private void completeWithErrorEvent(SseEmitter emitter, Throwable error) {
        String message = error.getMessage() == null ? "服务端处理失败" : error.getMessage();
        try {
            emitter.send(event("error", Map.of("message", message)));
        } catch (Exception e) {
            log.warn("❌ 推送错误事件失败", e);
        } finally {
            try {
                emitter.complete();
            } catch (Exception e) {
                log.warn("❌ 关闭 SSE 失败", e);
            }
        }
    }

    /**
     * 辅助方法用于将事件发送到emitter
     * @param emitter SseEmitter
     * @param event Event
     */
    private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException e) {
            // 通常是客户端断开；抛成 runtime，让 RxJava 走到 onError 分支
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 辅助方法，用于构建event种的内容
     * @param type 类型（start、delta、error、done）分别表明事件的开始、输出、错误和完成
     * @param data 数据
     * @return 事件构建器
     */
    private SseEmitter.SseEventBuilder event(String type, Object data) {
        return SseEmitter.event().data(Map.of("type", type, "data", data), MediaType.APPLICATION_JSON);
    }

    private ChatCommandEntity getChatCommandEntity(List<UserChatReqDTO.File> files, String appId, String agentId,
                                                   String userId, String sessionId, String workDir, List<String> texts) {
        List<ChatCommandEntity.Content.Text> textList = new ArrayList<>(texts.stream()
                .map(ChatCommandEntity.Content.Text::new).toList());
        List<ChatCommandEntity.Content.InlineData> inlineDataList = new ArrayList<>();

        for (UserChatReqDTO.File file : files) {
            String key = file.getKey();
            String mimeType = file.getMimeType();

            if (!filesUploadService.exists(key)) {
                log.error("❌ 文件不存在!");
                continue;
            }

            try {
                // PDF抽取成文本：当前模型（DeepSeek）不支持file/image内容块
                if (PDF_MIME.equalsIgnoreCase(mimeType)) {
                    String pdfText = filesUploadService.extractPdfText(key);
                    textList.add(new ChatCommandEntity.Content.Text(StringUtils.hasText(pdfText)
                            ? "【用户上传的PDF文件内容】\n" + pdfText
                            : "【用户上传的PDF未能提取到文本，可能是扫描件或图片型PDF】"));
                } else {
                    byte[] bytes = filesUploadService.load(key).getContentAsByteArray();
                    inlineDataList.add(new ChatCommandEntity.Content.InlineData(bytes, mimeType));
                }
            } catch (Exception e) {
                log.error("❌ 文件加载错误!", e);
            }
        }

        return ChatCommandEntity.builder()
                .agentAppId(appId)
                .agentId(agentId)
                .userId(userId)
                .sessionId(sessionId)
                .workDir(workDir)
                .textList(textList)
                .fileList(java.util.Collections.emptyList())
                .inlineDataList(inlineDataList)
                .build();
    }
}