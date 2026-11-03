package cn.syo.domain.client.service.config.impl;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.client.model.dto.ClientAgentConfigDTO;
import cn.syo.domain.client.model.dto.ClientAgentModelsDTO;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.model.entity.ClientAgentModelConfigEntity;
import cn.syo.domain.agent.repository.IClientAgentConfigRepository;
import cn.syo.domain.client.service.config.IClientConfigManager;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.domain.common.ModelListClient;
import io.jsonwebtoken.lang.Collections;
import io.netty.util.internal.StringUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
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

    @Override
    public ClientAgentModelsDTO updateClientAgentConfig(ClientAgentConfigDTO clientAgentConfigDTO) {

        // 获取输入信息
        String providerType = clientAgentConfigDTO.getProvider();
        String baseUrl = clientAgentConfigDTO.getBaseUrl();
        String apiKey = clientAgentConfigDTO.getApiKey();
        String clientId = clientAgentConfigDTO.getClientId();
        String completionsPath = clientAgentConfigDTO.getCompletionsPath();
        String embeddingsPath = clientAgentConfigDTO.getEmbeddingsPath();
        String defaultModel = clientAgentConfigDTO.getDefaultModel();
        ClientAgentModelsDTO clientAgentModelsDTO = new ClientAgentModelsDTO();
        clientAgentModelsDTO.setClientId(clientId);

        // 请求模型列表
        List<ModelListClient.ModelInfo> models = new ArrayList<>();
        try {
            if (providerType.equalsIgnoreCase("OpenAi")) {
                models = ModelListClient.list(baseUrl, apiKey);
            }

            if (providerType.equalsIgnoreCase("Anthropic")) {
                models = ModelListClient.list(baseUrl, apiKey, ModelListClient.AuthStyle.ANTHROPIC, Duration.ofSeconds(10));
            }

            if (providerType.equalsIgnoreCase("Gemini")) {
                models = ModelListClient.list(baseUrl, apiKey, ModelListClient.AuthStyle.GEMINI, Duration.ofSeconds(10));
            }
        } catch (Exception e) {
            // 获取模型失败但是用户输入模型则用用户的模型
            if (!StringUtil.isNullOrEmpty(defaultModel)) {
                clientAgentModelsDTO.setDefaultModel(defaultModel);
                clientAgentModelsDTO.getModels().add(defaultModel);
            }
            log.error("❌ 提供的llm提供商获取不到模型信息!");
        }

        // 如果没获取到模型列表则先存储用户给的并返回
        if (!Collections.isEmpty(models)) {
            // 模型列表和默认模型处理
            List<String> modelList = models.stream().map(ModelListClient.ModelInfo::id).toList();
            clientAgentModelsDTO.setModels(modelList);
            if (!modelList.contains(defaultModel)) {
                clientAgentModelsDTO.setDefaultModel(modelList.get(0));
            } else {
                clientAgentModelsDTO.setDefaultModel(defaultModel);
            }

            // 存储到内存
            clientAgentConfigRepository.updateClientAgentConfig(ClientAgentConfigEntity.builder().
                    clientId(clientId)
                    .provider(providerType)
                    .baseUrl(baseUrl)
                    .apiKey(apiKey)
                    .completionsPath(completionsPath)
                    .embeddingsPath(embeddingsPath)
                    .defaultModel(clientAgentModelsDTO.getDefaultModel())
                    .models(String.join(",", clientAgentModelsDTO.getModels()))
                    .build());
        }

        // 删除对应的动态Bean
        AiAgentConfigTableVO aiAgentConfigTableVO = aiAgentAutoConfigProperty.getTables().get("RockySSHAgent");
        String appId = aiAgentConfigTableVO.getAgentApp().getId();
        String agentId = aiAgentConfigTableVO.getAgentModule().getAgents().get(0).getAgentId();
        for (var model: clientAgentModelsDTO.getModels()) {
            String targetBeanName = "DYN-" + appId + "-" + clientId + "-" + agentId + "-" + model;
            applicationContextVisitor.remove(targetBeanName);
        }

        return clientAgentModelsDTO;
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
                    .clientId(clientId)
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
