package cn.syo.domain.client.service.config.impl;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.client.model.dto.ClientAgentConfigDTO;
import cn.syo.domain.client.model.dto.ClientAgentModelsDTO;
import cn.syo.domain.client.model.entity.ClientAgentCapabilitiesEntity;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.model.entity.ClientAgentModelConfigEntity;
import cn.syo.domain.agent.repository.IClientAgentConfigRepository;
import cn.syo.domain.client.service.config.IClientConfigManager;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.domain.common.ModelListClient;
import cn.syo.domain.common.ModelUrlPolicy;
import cn.syo.types.exception.AppException;
import io.jsonwebtoken.lang.Collections;
import io.netty.util.internal.StringUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * @author syo
 * @description 客户端配置管理
 * @date 2026-10-29 09:16
 */
@Slf4j
@Service
public class ClientConfigManager implements IClientConfigManager {

    @Resource
    private IClientAgentConfigRepository clientAgentConfigRepository;

    @Resource
    private AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    private ApplicationContextVisitor applicationContextVisitor;

    @Autowired(required = false)
    private ModelUrlPolicy modelUrlPolicy;

    private ModelUrlPolicy urlPolicy() {
        return modelUrlPolicy == null ? ModelUrlPolicy.strict() : modelUrlPolicy;
    }

    @Override
    public ClientAgentModelsDTO updateClientAgentConfig(ClientAgentConfigDTO clientAgentConfigDTO) {

        // 1. 获取输入信息
        String providerType = clientAgentConfigDTO.getProvider();
        ModelUrlPolicy policy = urlPolicy();
        String baseUrl = policy.validateAndNormalize(clientAgentConfigDTO.getBaseUrl());
        Long userId = clientAgentConfigDTO.getUserId();
        String apiKey = clientAgentConfigDTO.getApiKey();
        String clientId = clientAgentConfigDTO.getClientId();
        String completionsPath = policy.validateRelativePath(clientAgentConfigDTO.getCompletionsPath(), "completionsPath");
        String embeddingsPath = policy.validateRelativePath(clientAgentConfigDTO.getEmbeddingsPath(), "embeddingsPath");
        String defaultModel = clientAgentConfigDTO.getDefaultModel();
        ClientAgentModelsDTO clientAgentModelsDTO = new ClientAgentModelsDTO();

        // 2. 请求模型列表：策略违规（非法地址/内网/重定向）必须直接失败且不保存；仅普通拉取失败才降级使用手动默认模型
        List<ModelListClient.ModelInfo> models = new ArrayList<>();
        try {
            if ("OpenAi".equalsIgnoreCase(providerType)) {
                models = ModelListClient.list(baseUrl, apiKey, ModelListClient.AuthStyle.BEARER, Duration.ofSeconds(15), policy);
            }

            if ("Anthropic".equalsIgnoreCase(providerType)) {
                models = ModelListClient.list(baseUrl, apiKey, ModelListClient.AuthStyle.ANTHROPIC, Duration.ofSeconds(10), policy);
            }

            if ("Gemini".equalsIgnoreCase(providerType)) {
                models = ModelListClient.list(baseUrl, apiKey, ModelListClient.AuthStyle.GEMINI, Duration.ofSeconds(10), policy);
            }
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            // 3. 地址合法但模型列表暂不可用：若用户提供了默认模型，则回退使用该模型
            if (Collections.isEmpty(models) && !StringUtil.isNullOrEmpty(defaultModel)) {
                clientAgentModelsDTO.setDefaultModel(defaultModel);
                clientAgentModelsDTO.getModels().add(defaultModel);
            }
            log.error("❌ 提供的llm提供商获取不到模型信息!");
        }

        // 4. 如果获取到了以这个为准
        if (!Collections.isEmpty(models)) {
            // 模型列表和默认模型处理
            List<String> modelList = models.stream().map(ModelListClient.ModelInfo::id).toList();
            clientAgentModelsDTO.setModels(modelList);
            if (!modelList.contains(defaultModel)) {
                clientAgentModelsDTO.setDefaultModel(modelList.get(0));
            } else {
                clientAgentModelsDTO.setDefaultModel(defaultModel);
            }
        }

        // 5. 存储(先更新缓存再存储到数据库)，保留已有的能力配置
        ClientAgentConfigEntity existing = clientAgentConfigRepository.getClientAgentConfig(clientId);
        clientAgentConfigRepository.updateClientAgentConfig(ClientAgentConfigEntity.builder()
                .clientId(clientId)
                .provider(providerType)
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .completionsPath(completionsPath)
                .embeddingsPath(embeddingsPath)
                .defaultModel(clientAgentModelsDTO.getDefaultModel())
                .models(String.join(",", clientAgentModelsDTO.getModels()))
                .capabilities(existing == null ? null : existing.getCapabilities())
                .build());

        // 6. 删除对应的动态Bean
        removeDynamicRunners(clientId, clientAgentModelsDTO.getModels());

        return clientAgentModelsDTO;
    }

    @Override
    public ClientAgentCapabilitiesEntity updateClientAgentCapabilities(String clientId,
                                                                       ClientAgentCapabilitiesEntity capabilities) {
        ClientAgentConfigEntity entity = clientAgentConfigRepository.getClientAgentConfig(clientId);
        if (entity == null) {
            entity = ClientAgentConfigEntity.builder().clientId(clientId).build();
        }
        entity.setCapabilities(capabilities);
        clientAgentConfigRepository.updateClientAgentConfig(entity);

        if (entity.getModels() != null && !entity.getModels().isBlank()) {
            removeDynamicRunners(clientId, Arrays.stream(entity.getModels().split(",")).toList());
        }
        return capabilities;
    }

    @Override
    public ClientAgentCapabilitiesEntity getClientAgentCapabilities(String clientId) {
        ClientAgentConfigEntity entity = clientAgentConfigRepository.getClientAgentConfig(clientId);
        return entity == null ? null : entity.getCapabilities();
    }

    private void removeDynamicRunners(String clientId, List<String> models) {
        if (models == null || models.isEmpty()) {
            return;
        }
        AiAgentConfigTableVO aiAgentConfigTableVO = aiAgentAutoConfigProperty.getTables().get("RockySSHAgent");
        if (aiAgentConfigTableVO == null || aiAgentConfigTableVO.getAgentApp() == null
                || aiAgentConfigTableVO.getAgentModule() == null
                || aiAgentConfigTableVO.getAgentModule().getAgents() == null
                || aiAgentConfigTableVO.getAgentModule().getAgents().isEmpty()) {
            return;
        }
        String appId = aiAgentConfigTableVO.getAgentApp().getId();
        String agentId = aiAgentConfigTableVO.getAgentModule().getAgents().get(0).getAgentId();
        for (String model : models) {
            if (model == null || model.isBlank()) {
                continue;
            }
            applicationContextVisitor.remove("DYN-" + appId + "-" + clientId + "-" + agentId + "-" + model);
        }
    }

    @Override
    public ClientAgentConfigEntity getClientAgentConfig(String clientId) {
        return clientAgentConfigRepository.getClientAgentConfig(clientId);
    }

    @Override
    public ClientAgentModelsDTO getClientAgentModels(String clientId) {
        ClientAgentModelConfigEntity clientAgentModelConfig = clientAgentConfigRepository.getClientAgentModelConfig(clientId);
        if (clientAgentModelConfig != null) {
            return ClientAgentModelsDTO.builder()
                    .defaultModel(clientAgentModelConfig.getDefaultModel())
                    .models(Arrays.stream(clientAgentModelConfig.getModels().split(",")).toList())
                    .build();
        }
        return null;
    }

    @Override
    public boolean updateClientAgentDefaultModel(String clientId, String selectedModel) {
        return clientAgentConfigRepository.updateClientAgentModelConfig(clientId, selectedModel);
    }
}
