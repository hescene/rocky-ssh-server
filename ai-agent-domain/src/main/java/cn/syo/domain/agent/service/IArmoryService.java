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
     * 静态装配（由yml配置文件控制装配）
     * @param agentTables AgentApp配置表
     */
    void staticArmoryAgents(List<AiAgentConfigTableVO> agentTables);


    /**
     * 由yml生成基础配置，并由程序控制最终的装配数据
     * @param dynamicAgentConfig 动态装配的AgentApp配置
     * @param endArmoryClazz 结束节点
     * @param <T> 结束节点类
     */
    <T> void dynamicArmoryClientAgents(AiAgentConfigTableVO dynamicAgentConfig, Class<T> endArmoryClazz);
}
