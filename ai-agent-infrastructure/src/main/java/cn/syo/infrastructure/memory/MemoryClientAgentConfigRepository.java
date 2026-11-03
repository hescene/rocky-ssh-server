package cn.syo.infrastructure.memory;

import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.model.entity.ClientAgentModelConfigEntity;
import cn.syo.domain.agent.repository.IClientAgentConfigRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author syo
 * @description 客户端Agent配置表
 * @date 2026-11-03 23:02
 */
@Slf4j
@Repository
public class MemoryClientAgentConfigRepository implements IClientAgentConfigRepository {

    // 客户端对应的Agent配置
    private final ConcurrentHashMap<String, ClientAgentConfigEntity> clientAgentConfigs = new ConcurrentHashMap<>();

    @Override
    public void updateClientAgentConfig(ClientAgentConfigEntity clientAgentConfigEntity) {
        clientAgentConfigs.put(clientAgentConfigEntity.getClientId(), clientAgentConfigEntity);
    }

    @Override
    public ClientAgentModelConfigEntity getClientAgentModelConfig(String clientId) {
        ClientAgentConfigEntity clientAgentConfigEntity = clientAgentConfigs.getOrDefault(clientId, null);

        if (clientAgentConfigEntity != null) {
            return ClientAgentModelConfigEntity.builder()
                    .clientId(clientAgentConfigEntity.getClientId())
                    .defaultModel(clientAgentConfigEntity.getDefaultModel())
                    .models(clientAgentConfigEntity.getModels())
                    .build();
        }
        return null;
    }

    @Override
    public ClientAgentConfigEntity getClientAgentConfig(String clientId) {
        return clientAgentConfigs.getOrDefault(clientId, null);

    }

    @Override
    public boolean updateClientAgentModelConfig(String clientId, String selectedModel) {
        synchronized (clientAgentConfigs) {
            ClientAgentConfigEntity clientAgentConfigEntity = clientAgentConfigs.get(clientId);

            if (clientAgentConfigEntity == null) {
                return false;
            }

            clientAgentConfigEntity.setDefaultModel(selectedModel);

            if (!clientAgentConfigEntity.getModels().contains(selectedModel)) {
                clientAgentConfigEntity.setModels(clientAgentConfigEntity.getModels() + "," + selectedModel);
            }
            return true;
        }
    }

}
