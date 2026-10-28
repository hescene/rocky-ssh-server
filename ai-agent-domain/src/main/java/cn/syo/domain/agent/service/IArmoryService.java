package cn.syo.domain.agent.service;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO;

import java.util.List;

/**
 * @author syo
 * @description 装配接口
 * @date 2026-10-17 20:09
 */
public interface IArmoryService {
    /**
     * 组装Agent
     * @param agentTables 所有Agent元信息表
     */
    void acceptArmoryAgents(List<AiAgentConfigTableVO> agentTables);

    void acceptArmoryClientAgents(AiAgentConfigTableVO sshAgent, String clientId, String model);
}
