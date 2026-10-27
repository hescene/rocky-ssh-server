package cn.syo.domain.agent.service;

import cn.syo.domain.agent.model.entity.ChatCommandEntity;
import cn.syo.domain.agent.model.entity.ChatResultEntity;
import cn.syo.domain.agent.model.entity.StreamChatResultEntity;
import cn.syo.domain.agent.model.valobj.UserSessionVO;
import com.google.adk.sessions.Session;
import java.util.List;

/**
 * @author syo
 * @description 聊天接口
 * @date 2026-10-22 16:17
 */
public interface IChatService {



    /**
     * 查询所有App
     * @return 所有App Id
     */
    List<String> queryAllAppId();

    /**
     * 查询App对应的所有注册的Agent Id
     * @param appId app id
     * @return 该app所有已经装配并注册的agent id
     */
    List<String> queryAppAllRegisteredAgentId(String appId) throws Exception;

    /**
     * 获取唯一的会话
     * @param userSession 会话空间
     * @param sessionId 会话id
     * @return 会话，如果没找到返回null
     */
    Session getSession(UserSessionVO userSession, String sessionId);

    /**
     * 在会话空间中找到一个会话即可
     * @param userSession 会话空间
     * @return 会话，如果没找到返回null
     */
    Session getOneSession(UserSessionVO userSession);

    /**
     * 在会话空间中找到所有会话
     * @param userSession 会话空间
     * @return 所有会话信息
     */
    List<Session> getUserSessions(UserSessionVO userSession);

    /**
     * 为app-agent-user创建新的会话
     * @param userSession 新会话所属空间
     * @return 新会话
     * @throws Exception 异常
     */
    Session createSession(UserSessionVO userSession) throws Exception;

    /**
     * 在会话空间创建新会话并返回聊天结果
     * @param appId app id
     * @param agentId agent id
     * @param userId user id
     * @param message 用户信息
     * @return 聊天结果
     */
    ChatResultEntity chatWithNewSession(String appId, String agentId, String userId, String message);


    /**
     * 聊天并返回结果
     * @param agentId agent id
     * @param userId user id
     * @param sessionId session id
     * @param message 用户信息
     * @return 聊天结果
     */
    ChatResultEntity chatWithSpecificSession(String appId, String agentId, String userId, String sessionId, String message);

    /**
     * 在会话空间创建新会话并返回聊天结果
     * @param appId app id
     * @param agentId agent id
     * @param userId user id
     * @param message 用户信息
     * @return 聊天结果
     */
    StreamChatResultEntity streamChatWithNewSession(String appId, String agentId, String userId, String message);


    /**
     * 聊天并返回结果
     * @param agentId agent id
     * @param userId user id
     * @param sessionId session id
     * @param message 用户信息
     * @return 聊天结果
     */
    StreamChatResultEntity streamChatWithSpecificSession(String appId, String agentId, String userId, String sessionId, String message);


    ChatResultEntity chatWithNewSession(ChatCommandEntity chatCommandEntity);
    ChatResultEntity chatWithSpecificSession(ChatCommandEntity chatCommandEntity);
    StreamChatResultEntity streamChatWithNewSession(ChatCommandEntity chatCommandEntity);
    StreamChatResultEntity streamChatWithSpecificSession(ChatCommandEntity chatCommandEntity);
}
