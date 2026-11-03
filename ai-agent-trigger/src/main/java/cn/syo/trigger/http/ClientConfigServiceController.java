package cn.syo.trigger.http;

import cn.syo.api.IClientConfigService;
import cn.syo.api.dto.req.ClientAgentConfigUpdateReqDTO;
import cn.syo.api.dto.resp.ClientAgentConfigRespDTO;
import cn.syo.api.response.Response;
import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;
import cn.syo.domain.agent.model.valobj.properties.AiAgentAutoConfigProperty;
import cn.syo.domain.agent.service.armory.ArmoryService;
import cn.syo.domain.agent.service.armory.node.RunnerArmoryNode;
import cn.syo.domain.client.model.dto.ClientAgentConfigDTO;
import cn.syo.domain.client.model.dto.ClientAgentModelsDTO;
import cn.syo.domain.client.model.entity.ClientAgentConfigEntity;
import cn.syo.domain.client.service.config.IClientConfigManager;
import cn.syo.domain.common.ApplicationContextVisitor;
import cn.syo.domain.common.DeepCopyUtil;
import cn.syo.types.enums.ResponseCode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/ai-agent/api/v1/")
@CrossOrigin(origins = "*")
public class ClientConfigServiceController implements IClientConfigService {

    @Resource
    private IClientConfigManager clientConfigManager;

    @Resource
    private AiAgentAutoConfigProperty aiAgentAutoConfigProperty;

    @Resource
    private ApplicationContextVisitor applicationContextVisitor;

    @Resource
    private ArmoryService armoryService;

    @Override
    @RequestMapping(value = "update_client_agent_config", method = RequestMethod.POST)
    public Response<ClientAgentConfigRespDTO> updateClientAgentConfig(@RequestBody ClientAgentConfigUpdateReqDTO clientAgentConfigUpdateReqDTO) {
        // 如果为空则返回未知参数失败
        if (clientAgentConfigUpdateReqDTO == null) {
            return Response.<ClientAgentConfigRespDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .data(null)
                    .build();
        }

        // 更新客户端配置
        ClientAgentConfigDTO clientAgentConfigDTO = ClientAgentConfigDTO.builder()
                .clientId(clientAgentConfigUpdateReqDTO.getClientId())
                .provider(clientAgentConfigUpdateReqDTO.getProvider())
                .baseUrl(clientAgentConfigUpdateReqDTO.getBaseUrl())
                .apiKey(clientAgentConfigUpdateReqDTO.getApiKey())
                .completionsPath(clientAgentConfigUpdateReqDTO.getCompletionsPath())
                .embeddingsPath(clientAgentConfigUpdateReqDTO.getCompletionsPath())
                .defaultModel(clientAgentConfigUpdateReqDTO.getDefaultModel())
                .build();
        ClientAgentModelsDTO clientAgentModelsDTO = clientConfigManager.updateClientAgentConfig(clientAgentConfigDTO);

        // 返回客户端生效的模型和可用模型列表
        ClientAgentConfigRespDTO resp = ClientAgentConfigRespDTO.builder()
                .clientId(clientAgentModelsDTO.getClientId())
                .defaultModel(clientAgentModelsDTO.getDefaultModel())
                .models(clientAgentModelsDTO.getModels())
                .build();

        return Response.<ClientAgentConfigRespDTO>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(resp)
                .build();
    }

    @Override
    @RequestMapping(value = "get_client_agent_models", method = RequestMethod.GET)
    public Response<ClientAgentConfigRespDTO> getClientAgentModels(@RequestParam String clientId) {
        ClientAgentModelsDTO clientAgentModels = clientConfigManager.getClientAgentModels(clientId);

        if (clientAgentModels != null) {
            ClientAgentConfigRespDTO resp = ClientAgentConfigRespDTO.builder()
                    .clientId(clientAgentModels.getClientId())
                    .defaultModel(clientAgentModels.getDefaultModel())
                    .models(clientAgentModels.getModels())
                    .build();

            return Response.<ClientAgentConfigRespDTO>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(resp)
                    .build();
        }
        return Response.<ClientAgentConfigRespDTO>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(null)
                .build();
    }

    @Override
    @RequestMapping(value = "client_select_agent_model", method = RequestMethod.PUT)
    public Response<Boolean> clientSelectAgentModel(@RequestParam String appId, @RequestParam String clientId, @RequestParam String model) {
        // 1. 查询model是否合法 // TODO

        // 2. 先更新默认模型
        boolean result = clientConfigManager.updateClientAgentDefaultModel(clientId, model);
        if (!result) {
            return Response.<Boolean>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(false)
                    .build();
        }

        // 3. 原静态数据拷贝构建动态数据
        AiAgentConfigTableVO staticAiAgentConfigTable = aiAgentAutoConfigProperty.getTables().get(appId);
        AiAgentConfigTableVO dynamicAiAgentConfigTable = DeepCopyUtil.copy(staticAiAgentConfigTable, AiAgentConfigTableVO.class);

        // 4. 获取目标RunnerBean名称
        String originalAppId = dynamicAiAgentConfigTable.getAgentApp().getId();
        String originalAppName = dynamicAiAgentConfigTable.getAgentApp().getName();
        String originalAgentId = dynamicAiAgentConfigTable.getAgentModule().getAgents().get(0).getAgentId();
        String originalAgentName = dynamicAiAgentConfigTable.getAgentModule().getAgents().get(0).getAgentName();
        String targetRegisteredBeanName = "DYN-" + originalAppId + "-" + clientId + "-" + originalAgentId + "-" + model;

        // 5. 构建动态RunnerBean的约束
        if (!originalAgentId.equalsIgnoreCase(originalAgentName) && !originalAppId.equalsIgnoreCase(originalAppName)) {
            return Response.<Boolean>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(false)
                    .build();
        }

        // 6. 如果不存在运行环境则构建动态数据
        if (applicationContextVisitor.getBean(targetRegisteredBeanName) == null) {

            // appId变为 -> {DYN - appId - clientId}
            dynamicAiAgentConfigTable.getAgentApp().setId("DYN-" + originalAgentId + "-" + clientId);

            // 访问端点更新 // TODO需要判断Anthropic
            ClientAgentConfigEntity clientAgentConfig = clientConfigManager.getClientAgentConfig(clientId);
            AiAgentConfigTableVO.AgentModule.AiApi aiApi = dynamicAiAgentConfigTable.getAgentModule().getAiApi();
            aiApi.setBaseUrl(clientAgentConfig.getBaseUrl());
            aiApi.setApiKey(clientAgentConfig.getApiKey());

            // 保持第一个ChatModel为更新的ChatModel
            List<AiAgentConfigTableVO.AgentModule.ChatModel> models = dynamicAiAgentConfigTable.getAgentModule().getModels();
            AiAgentConfigTableVO.AgentModule.ChatModel newChatModel = models.get(0);
            newChatModel.setModelId(model);
            newChatModel.setModelName(model);
            models.clear();
            models.add(newChatModel);

            // AgentId变为 -> {AgentId - ModelId}
            List<AiAgentConfigTableVO.AgentModule.Agent> agents = dynamicAiAgentConfigTable.getAgentModule().getAgents();
            agents.get(0).setAgentId(agents.get(0).getAgentId() + "-" + model);
            agents.get(0).setAgentModelId(model);

            armoryService.dynamicArmoryClientAgents(dynamicAiAgentConfigTable, RunnerArmoryNode.class);
        }

        return Response.<Boolean>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(true)
                .build();
    }
}