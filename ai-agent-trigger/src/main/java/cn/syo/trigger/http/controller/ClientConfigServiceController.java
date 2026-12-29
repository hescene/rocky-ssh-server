package cn.syo.trigger.http.controller;

import cn.syo.trigger.ws.ClientIdentity;
import cn.syo.api.IClientConfigService;
import cn.syo.api.model.ClientAgentCapabilitiesDTO;
import cn.syo.api.model.req.ClientAgentConfigUpdateReqDTO;
import cn.syo.api.model.resp.ClientAgentConfigRespVO;
import cn.syo.api.response.Response;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.AiAgentRegisterVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.armory.ArmoryService;
import cn.syo.domain.agent.service.armory.node.RunnerArmoryNode;
import cn.syo.domain.client.model.dto.ClientAgentConfigDTO;
import cn.syo.domain.client.model.dto.ClientAgentModelsDTO;
import cn.syo.domain.client.model.entity.ClientAgentCapabilitiesEntity;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.service.config.IClientConfigManager;
import cn.syo.domain.client.service.config.impl.ClientConfigManager;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.domain.common.DeepCopyUtil;
import cn.syo.domain.common.ModelUrlPolicy;
import cn.syo.domain.user.context.AuthContext;
import cn.syo.types.enums.ResponseCode;
import cn.syo.types.exception.AppException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static cn.syo.types.exception.ExceptionCause.INVALID_VALUE_ERROR;
import static cn.syo.types.exception.ExceptionCause.MODEL_ASSEMBLY_FAILED;

@Slf4j
@RestController
@RequestMapping("/ai-agent/api/v1/")
@CrossOrigin(origins = "*")
public class ClientConfigServiceController implements IClientConfigService {

    private static final Set<String> LOCAL_TOOL_ALLOWLIST = Set.of(
            "myToolCallbackProvider",
            "fileToolCallbackProvider",
            "terminalToolCallbackProvider",
            "remoteTerminalToolCallbackProvider");

    private static final Set<String> MCP_TRANSPORTS = Set.of("sse", "stream-http", "stdio");

    @Resource
    private IClientConfigManager clientConfigManager;

    @Resource
    private AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    private ApplicationContextVisitor applicationContextVisitor;

    @Resource
    private ArmoryService armoryService;

    @Autowired(required = false)
    private ModelUrlPolicy modelUrlPolicy;

    /** 正在装配的 Runner，按 Bean 名称登记。并发请求等待同一次装配，结束即移除 */
    private final ConcurrentHashMap<String, CompletableFuture<Response<Boolean>>> runnerAssemblies = new ConcurrentHashMap<>();

    private ModelUrlPolicy urlPolicy() {
        return modelUrlPolicy == null ? ModelUrlPolicy.strict() : modelUrlPolicy;
    }

    @Override
    @RequestMapping(value = "update_client_agent_config", method = RequestMethod.POST)
    public Response<ClientAgentConfigRespVO> updateClientAgentConfig(@RequestBody ClientAgentConfigUpdateReqDTO clientAgentConfigUpdateReqDTO) {
        try {
            if (clientAgentConfigUpdateReqDTO == null) {
                throw new AppException(INVALID_VALUE_ERROR);
            }

            // 1. 无论自部署还是官方部署，配置模型均强制要求登录身份
            String rawClientId = clientAgentConfigUpdateReqDTO.getClientId();
            String effectiveClientId = ClientIdentity.required(rawClientId);
            Long userId = AuthContext.userId();

            // 2. 替换client id
            clientAgentConfigUpdateReqDTO.setClientId(effectiveClientId);

            // 3. 更新客户端配置
            ClientAgentConfigDTO clientAgentConfigDTO = ClientAgentConfigDTO.builder()
                    .clientId(effectiveClientId)
                    .userId(userId)
                    .provider(clientAgentConfigUpdateReqDTO.getProvider())
                    .baseUrl(clientAgentConfigUpdateReqDTO.getBaseUrl())
                    .apiKey(clientAgentConfigUpdateReqDTO.getApiKey())
                    .completionsPath(clientAgentConfigUpdateReqDTO.getCompletionsPath())
                    .embeddingsPath(clientAgentConfigUpdateReqDTO.getEmbeddingsPath())
                    .defaultModel(clientAgentConfigUpdateReqDTO.getDefaultModel())
                    .build();
            ClientAgentModelsDTO clientAgentModelsDTO = clientConfigManager.updateClientAgentConfig(clientAgentConfigDTO);

            // 4. 返回客户端生效的模型和可用模型列表
            ClientAgentConfigRespVO resp = ClientAgentConfigRespVO.builder()
                    .clientId(rawClientId)
                    .defaultModel(clientAgentModelsDTO.getDefaultModel())
                    .models(clientAgentModelsDTO.getModels())
                    .build();
            return Response.ok(resp);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (AppException e) {
            return Response.fail(e);
        } catch (Exception e) {
            return Response.unknown();
        }
    }

    @Override
    @RequestMapping(value = "get_client_agent_models", method = RequestMethod.GET)
    public Response<ClientAgentConfigRespVO> getClientAgentModels(@RequestParam String clientId) {
        ClientAgentModelsDTO clientAgentModels = clientConfigManager.getClientAgentModels(ClientIdentity.required(clientId));

        if (clientAgentModels != null) {
            ClientAgentConfigRespVO resp = ClientAgentConfigRespVO.builder()
                    .clientId(clientId)
                    .defaultModel(clientAgentModels.getDefaultModel())
                    .models(clientAgentModels.getModels())
                    .build();

            return Response.<ClientAgentConfigRespVO>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(resp)
                    .build();
        }
        return Response.<ClientAgentConfigRespVO>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(null)
                .build();
    }

    @Override
    @RequestMapping(value = "client_select_agent_model", method = RequestMethod.PUT)
    public Response<Boolean> clientSelectAgentModel(@RequestParam String appId, @RequestParam String clientId, @RequestParam String model) {
        clientId = ClientIdentity.required(clientId);
        String trimmedModel = model == null ? "" : model.trim();
        if (!StringUtils.hasText(trimmedModel)) {
            return Response.fail(INVALID_VALUE_ERROR.code(), INVALID_VALUE_ERROR.msg());
        }

        // 服务重启后配置可能丢失，保留客户端据此重新上报配置的约定。
        if (clientConfigManager.getClientAgentConfig(clientId) == null) {
            return Response.ok(false);
        }

        // 先查静态模板元数据定位单 Runner Bean 名称，命中缓存时跳过深拷贝与重装配
        AiAgentConfigTableVO staticAiAgentConfigTable = aiAgentAutoConfigProperty.getTables().get(appId);
        if (staticAiAgentConfigTable == null
                || staticAiAgentConfigTable.getAgentApp() == null
                || staticAiAgentConfigTable.getAgentModule() == null
                || staticAiAgentConfigTable.getAgentModule().getAgents() == null
                || staticAiAgentConfigTable.getAgentModule().getAgents().isEmpty()) {
            return Response.ok(false);
        }

        String originalAppId = staticAiAgentConfigTable.getAgentApp().getId();
        String originalAppName = staticAiAgentConfigTable.getAgentApp().getName();
        String originalAgentId = staticAiAgentConfigTable.getAgentModule().getAgents().get(0).getAgentId();
        String originalAgentName = staticAiAgentConfigTable.getAgentModule().getAgents().get(0).getAgentName();
        // 单 Runner 键：按应用 + 客户端身份复用同一 Runner，切模型仅轻量切换，不重建 Runner
        String targetRegisteredBeanName = "DYN-" + originalAppId + "-" + clientId + "-" + originalAgentId;

        // 构建动态 Runner Bean 的约束
        if (!originalAgentId.equalsIgnoreCase(originalAgentName) && !originalAppId.equalsIgnoreCase(originalAppName)) {
            return Response.<Boolean>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(false)
                    .build();
        }

        Response<Boolean> assembled = ensureRunner(targetRegisteredBeanName, staticAiAgentConfigTable, clientId, trimmedModel);
        if (!Boolean.TRUE.equals(assembled.getData())) {
            return assembled;
        }

        // 装配失败时保留原来的默认模型。
        return Response.ok(clientConfigManager.updateClientAgentDefaultModel(clientId, trimmedModel));
    }

    /**
     * 确保目标 Runner 可用。同一 Runner 同时只装配一次，其余请求等待并共用结果，失败后的新请求可以重试。
     */
    private Response<Boolean> ensureRunner(String beanName, AiAgentConfigTableVO staticTable, String clientId, String model) {
        if (runnerReady(beanName)) {
            return Response.ok(true);
        }
        CompletableFuture<Response<Boolean>> mine = new CompletableFuture<>();
        CompletableFuture<Response<Boolean>> running = runnerAssemblies.putIfAbsent(beanName, mine);
        if (running != null) {
            return running.join();
        }
        try {
            // 查询之后、登记之前，另一请求可能刚好装配完成
            Response<Boolean> result = runnerReady(beanName)
                    ? Response.ok(true)
                    : assembleWithLatestConfig(beanName, staticTable, clientId, model);
            mine.complete(result);
            return result;
        } catch (RuntimeException | Error e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            runnerAssemblies.remove(beanName, mine);
        }
    }

    /**
     * 装配后核对配置，途中变更过则丢弃结果，按新配置重来。
     * 保存配置时先写入再移除 Runner，这里先注册再读取配置，因此旧配置的 Runner 总会被其中一方移除。
     */
    private Response<Boolean> assembleWithLatestConfig(String beanName, AiAgentConfigTableVO staticTable, String clientId, String model) {
        while (true) {
            ClientAgentConfigEntity used = clientConfigManager.getClientAgentConfig(clientId);
            if (used == null) {
                return Response.ok(false);
            }
            Response<Boolean> result = assembleRunner(staticTable, clientId, model, used);
            // 先看 Runner 再读配置：若 Runner 已被保存配置的请求移除，下面必能读到新配置
            boolean ready = runnerReady(beanName);

            ClientAgentConfigEntity latest = clientConfigManager.getClientAgentConfig(clientId);
            if (latest == null || ClientConfigManager.requiresRunnerRebuild(used, latest.getProvider(),
                    latest.getBaseUrl(), latest.getApiKey(), latest.getCompletionsPath())) {
                applicationContextVisitor.remove(beanName);
                log.info("装配期间模型配置已变更，丢弃本次结果并重新装配，应用={}", staticTable.getAgentApp().getId());
                continue;
            }
            if (!Boolean.TRUE.equals(result.getData())) {
                return result;
            }
            if (!ready) {
                log.error("动态装配结束后未找到可用的目标 Runner，应用={}", staticTable.getAgentApp().getId());
                return Response.fail(MODEL_ASSEMBLY_FAILED.code(), MODEL_ASSEMBLY_FAILED.msg());
            }
            log.info("动态装配单 Runner 成功，应用={}", staticTable.getAgentApp().getId());
            return result;
        }
    }

    private Response<Boolean> assembleRunner(AiAgentConfigTableVO staticAiAgentConfigTable, String clientId,
                                             String trimmedModel, ClientAgentConfigEntity clientAgentConfig) {
        String originalAppId = staticAiAgentConfigTable.getAgentApp().getId();
        String originalAgentId = staticAiAgentConfigTable.getAgentModule().getAgents().get(0).getAgentId();
        AiAgentConfigTableVO dynamicAiAgentConfigTable = DeepCopyUtil.copy(staticAiAgentConfigTable, AiAgentConfigTableVO.class);

        // appId变为 -> {DYN - appId - clientId}
        dynamicAiAgentConfigTable.getAgentApp().setId("DYN-" + originalAppId + "-" + clientId);

        // 访问端点更新并在装配前再次校验 URL 策略，防止历史/绕过保存的非法地址进入实际调用
        String safeBaseUrl;
        try {
            safeBaseUrl = urlPolicy().validateAndNormalize(clientAgentConfig.getBaseUrl());
        } catch (AppException e) {
            return Response.fail(e);
        }
        AiAgentConfigTableVO.AgentModule.AiApi aiApi = dynamicAiAgentConfigTable.getAgentModule().getAiApi();
        aiApi.setBaseUrl(safeBaseUrl);
        aiApi.setApiKey(clientAgentConfig.getApiKey());
        if (StringUtils.hasText(clientAgentConfig.getCompletionsPath())) {
            aiApi.setCompletionsPath(clientAgentConfig.getCompletionsPath().trim());
        }

        // 单 Runner 使用当前默认模型作为基础模型，具体轮次通过请求参数中的 modelId 动态覆盖
        String baseModel = StringUtils.hasText(clientAgentConfig.getDefaultModel())
                ? clientAgentConfig.getDefaultModel().trim()
                : trimmedModel;
        List<AiAgentConfigTableVO.AgentModule.ChatModel> models = dynamicAiAgentConfigTable.getAgentModule().getModels();
        AiAgentConfigTableVO.AgentModule.ChatModel newChatModel = models.get(0);
        newChatModel.setModelId(baseModel);
        newChatModel.setModelName(baseModel);
        // 动态客户端不继承静态模板的 temperature/topP/maxTokens 覆盖，避免 auto 或推理模型因不支持采样参数返回 400
        newChatModel.setModelConfig(null);
        models.clear();
        models.add(newChatModel);

        // 单 Runner 保持原 AgentId（不拼接 model 后缀），与 SshChatServiceAdapter 查表键一致
        List<AiAgentConfigTableVO.AgentModule.Agent> agents = dynamicAiAgentConfigTable.getAgentModule().getAgents();
        agents.get(0).setAgentId(originalAgentId);
        agents.get(0).setAgentModelId(baseModel);

        try {
            armoryService.dynamicArmoryClientAgents(dynamicAiAgentConfigTable, RunnerArmoryNode.class);
        } catch (AppException e) {
            return Response.fail(e);
        }
        return Response.ok(true);
    }

    private boolean runnerReady(String beanName) {
        return applicationContextVisitor.getBean(beanName) instanceof AiAgentRegisterVO agent
                && agent.getRunner() != null;
    }

    @Override
    @RequestMapping(value = "update_client_agent_capabilities", method = RequestMethod.POST)
    public Response<ClientAgentCapabilitiesDTO> updateClientAgentCapabilities(@RequestBody ClientAgentCapabilitiesDTO capabilities) {
        try {
            validateCapabilities(capabilities);
            capabilities.setClientId(ClientIdentity.required(capabilities.getClientId()));
            clientConfigManager.updateClientAgentCapabilities(capabilities.getClientId(), toCapabilitiesEntity(capabilities));
            return Response.ok(capabilities);
        } catch (AppException e) {
            return Response.fail(e);
        } catch (Exception e) {
            log.error("❌ 更新客户端能力配置失败", e);
            return Response.unknown();
        }
    }

    @Override
    @RequestMapping(value = "get_client_agent_capabilities", method = RequestMethod.GET)
    public Response<ClientAgentCapabilitiesDTO> getClientAgentCapabilities(@RequestParam String clientId) {
        try {
            String effectiveClientId = ClientIdentity.required(clientId);
            ClientAgentCapabilitiesEntity entity = clientConfigManager.getClientAgentCapabilities(effectiveClientId);
            return Response.ok(toCapabilitiesDTO(effectiveClientId, entity));
        } catch (Exception e) {
            log.error("❌ 查询客户端能力配置失败", e);
            return Response.unknown();
        }
    }

    private void validateCapabilities(ClientAgentCapabilitiesDTO capabilities) {
        if (capabilities == null || !StringUtils.hasText(capabilities.getClientId())) {
            throw new AppException(INVALID_VALUE_ERROR);
        }
        if (capabilities.getLocalTools() != null) {
            for (String tool : capabilities.getLocalTools()) {
                if (!LOCAL_TOOL_ALLOWLIST.contains(tool)) {
                    throw new AppException(INVALID_VALUE_ERROR);
                }
            }
        }
        if (capabilities.getClientTools() != null) {
            if (capabilities.getClientTools().size() > 50) {
                throw new AppException(INVALID_VALUE_ERROR);
            }
            for (ClientAgentCapabilitiesDTO.ClientToolDTO tool : capabilities.getClientTools()) {
                if (tool == null || !isSafeSkillName(tool.getName())) {
                    throw new AppException(INVALID_VALUE_ERROR);
                }
            }
        }
        if (capabilities.getMcpServers() != null) {
            if (capabilities.getMcpServers().size() > 20) {
                throw new AppException(INVALID_VALUE_ERROR);
            }
            for (ClientAgentCapabilitiesDTO.McpServerDTO mcp : capabilities.getMcpServers()) {
                if (mcp == null || !StringUtils.hasText(mcp.getName()) || !StringUtils.hasText(mcp.getTransport())) {
                    throw new AppException(INVALID_VALUE_ERROR);
                }
                String transport = mcp.getTransport().trim().toLowerCase(Locale.ROOT);
                if (!MCP_TRANSPORTS.contains(transport)) {
                    throw new AppException(INVALID_VALUE_ERROR);
                }
                switch (transport) {
                    case "sse" -> {
                        requireHttpUrl(mcp.getBaseUri());
                        if (!StringUtils.hasText(mcp.getSseEndpoint())) {
                            throw new AppException(INVALID_VALUE_ERROR);
                        }
                    }
                    case "stream-http" -> requireHttpUrl(mcp.getUri());
                    case "stdio" -> {
                        if (!StringUtils.hasText(mcp.getCommand())) {
                            throw new AppException(INVALID_VALUE_ERROR);
                        }
                    }
                    default -> {
                    }
                }
            }
        }
        if (capabilities.getSkills() != null) {
            if (capabilities.getSkills().size() > 50) {
                throw new AppException(INVALID_VALUE_ERROR);
            }
            for (ClientAgentCapabilitiesDTO.SkillDTO skill : capabilities.getSkills()) {
                if (skill == null || !isSafeSkillName(skill.getName())) {
                    throw new AppException(INVALID_VALUE_ERROR);
                }
            }
        }
    }

    private void requireHttpUrl(String value) {
        if (!StringUtils.hasText(value)
                || !(value.startsWith("http://") || value.startsWith("https://"))) {
            throw new AppException(INVALID_VALUE_ERROR);
        }
    }

    private boolean isSafeSkillName(String name) {
        return StringUtils.hasText(name)
                && name.length() <= 64
                && !name.contains("/")
                && !name.contains("\\")
                && !name.contains("..");
    }

    private ClientAgentCapabilitiesEntity toCapabilitiesEntity(ClientAgentCapabilitiesDTO dto) {
        return ClientAgentCapabilitiesEntity.builder()
                .localTools(dto.getLocalTools() == null ? List.of() : new ArrayList<>(dto.getLocalTools()))
                .clientTools(dto.getClientTools() == null ? List.of() : dto.getClientTools().stream()
                        .map(t -> ClientAgentCapabilitiesEntity.ClientTool.builder()
                                .id(t.getId())
                                .name(t.getName())
                                .description(t.getDescription())
                                .enabled(t.getEnabled())
                                .source(t.getSource())
                                .build())
                        .toList())
                .mcpServers(dto.getMcpServers() == null ? List.of() : dto.getMcpServers().stream()
                        .map(m -> ClientAgentCapabilitiesEntity.McpServer.builder()
                                .id(m.getId())
                                .name(m.getName())
                                .transport(m.getTransport())
                                .enabled(m.getEnabled())
                                .baseUri(m.getBaseUri())
                                .sseEndpoint(m.getSseEndpoint())
                                .uri(m.getUri())
                                .httpEndpoint(m.getHttpEndpoint())
                                .apiKey(m.getApiKey())
                                .connectTimeout(m.getConnectTimeout())
                                .requestTimeout(m.getRequestTimeout())
                                .command(m.getCommand())
                                .args(m.getArgs())
                                .env(m.getEnv())
                                .build())
                        .toList())
                .skills(dto.getSkills() == null ? List.of() : dto.getSkills().stream()
                        .map(s -> ClientAgentCapabilitiesEntity.Skill.builder()
                                .name(s.getName())
                                .description(s.getDescription())
                                .enabled(s.getEnabled())
                                .build())
                        .toList())
                .build();
    }

    private ClientAgentCapabilitiesDTO toCapabilitiesDTO(String clientId, ClientAgentCapabilitiesEntity entity) {
        if (entity == null) {
            return ClientAgentCapabilitiesDTO.builder()
                    .clientId(clientId)
                    .localTools(List.of())
                    .clientTools(List.of())
                    .mcpServers(List.of())
                    .skills(List.of())
                    .build();
        }
        return ClientAgentCapabilitiesDTO.builder()
                .clientId(clientId)
                .localTools(entity.getLocalTools() == null ? List.of() : entity.getLocalTools())
                .clientTools(entity.getClientTools() == null ? List.of() : entity.getClientTools().stream()
                        .map(t -> ClientAgentCapabilitiesDTO.ClientToolDTO.builder()
                                .id(t.getId())
                                .name(t.getName())
                                .description(t.getDescription())
                                .enabled(t.getEnabled())
                                .source(t.getSource())
                                .build())
                        .toList())
                .mcpServers(entity.getMcpServers() == null ? List.of() : entity.getMcpServers().stream()
                        .map(m -> ClientAgentCapabilitiesDTO.McpServerDTO.builder()
                                .id(m.getId())
                                .name(m.getName())
                                .transport(m.getTransport())
                                .enabled(m.getEnabled())
                                .baseUri(m.getBaseUri())
                                .sseEndpoint(m.getSseEndpoint())
                                .uri(m.getUri())
                                .httpEndpoint(m.getHttpEndpoint())
                                .apiKey(m.getApiKey())
                                .connectTimeout(m.getConnectTimeout())
                                .requestTimeout(m.getRequestTimeout())
                                .command(m.getCommand())
                                .args(m.getArgs())
                                .env(m.getEnv())
                                .build())
                        .toList())
                .skills(entity.getSkills() == null ? List.of() : entity.getSkills().stream()
                        .map(s -> ClientAgentCapabilitiesDTO.SkillDTO.builder()
                                .name(s.getName())
                                .description(s.getDescription())
                                .enabled(s.getEnabled())
                                .build())
                        .toList())
                .build();
    }
}
