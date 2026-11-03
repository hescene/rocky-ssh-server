package cn.syo.api;

import cn.syo.api.dto.req.ClientAgentConfigUpdateReqDTO;
import cn.syo.api.dto.resp.ClientAgentConfigRespDTO;
import cn.syo.api.response.Response;

/**
 * @author syo
 * @description 客户端配置服务
 * @date 2026-10-29 08:54
 */
public interface IClientConfigService {
    /**
     * 更新客户端LLM配置
     * @param clientAgentConfigUpdateReqDTO LLM配置
     * @return 获取的默认模型和可选模型列表
     */
    Response<ClientAgentConfigRespDTO> updateClientAgentConfig(ClientAgentConfigUpdateReqDTO clientAgentConfigUpdateReqDTO);

    /**
     * 获取当前客户端支持的模型和默认模型
     * @param clientId 客户端Id
     * @return 当前客户端配置支持的模型和默认模型
     */
    Response<ClientAgentConfigRespDTO> getClientAgentModels(String clientId);

    /**
     * 客户端选择其他模型时服务器需要加载运行环境
     * @param clientId 客户端Id
     * @param model 模型
     * @return 成功与否
     */
    Response<Boolean> clientSelectAgentModel(String appId, String clientId, String model);
}