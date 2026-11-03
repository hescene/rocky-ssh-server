package cn.syo.domain.agent.repository;

import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.model.entity.ClientAgentModelConfigEntity;

/**
 * @author syo
 * @description 客户端模型配置仓储接口
 * @date 2026-11-03 23:10
 */
public interface IClientAgentConfigRepository {
    /**
     * 更新客户端模型配置
     * @param clientAgentConfigEntity 客户端模型配置
     */
    void updateClientAgentConfig(ClientAgentConfigEntity clientAgentConfigEntity);


    /**
     * 获取客户端的模型配置
     * @param clientId 客户端Id
     * @return 客户端的模型列表信息
     */
    ClientAgentModelConfigEntity getClientAgentModelConfig(String clientId);

    /**
     * 获取客户端配置
     * @param clientId 客户端Id
     * @return 客户端模型配置
     */
    ClientAgentConfigEntity getClientAgentConfig(String clientId);

    /**
     * 更新客户端Ageng的模型
     * @param clientId 客户端Id
     * @param selectedModel 选择的模型
     * @return 执行结果
     */
    boolean updateClientAgentModelConfig(String clientId, String selectedModel);
}
