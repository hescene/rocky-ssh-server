package cn.syo.domain.client.service.config;

import cn.syo.domain.client.model.dto.ClientAgentConfigDTO;
import cn.syo.domain.client.model.dto.ClientAgentModelsDTO;
import cn.syo.domain.client.model.entity.ClientAgentCapabilitiesEntity;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;

/**
 * @author syo
 * @description 客户端配置管理
 * @date 2026-10-29 09:16
 */
public interface IClientConfigManager {
    ClientAgentModelsDTO updateClientAgentConfig(ClientAgentConfigDTO clientAgentConfigDTO);
    ClientAgentConfigEntity getClientAgentConfig(String clientId);
    ClientAgentModelsDTO getClientAgentModels(String clientId);
    boolean updateClientAgentDefaultModel(String clientId, String selectedModel);

    /**
     * 保存客户端能力配置，并让已注册的动态 Runner 失效，下次对话重新装配
     */
    ClientAgentCapabilitiesEntity updateClientAgentCapabilities(String clientId, ClientAgentCapabilitiesEntity capabilities);

    ClientAgentCapabilitiesEntity getClientAgentCapabilities(String clientId);
}
