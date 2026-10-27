package cn.syo.api;

import cn.syo.api.dto.req.UserChatReqDTO;
import cn.syo.api.dto.req.UserSessionDTO;
import cn.syo.api.dto.resp.AgentAppInfoDTO;
import cn.syo.api.dto.resp.AgentInfoDTO;
import cn.syo.api.dto.resp.DirectoryListingDTO;
import cn.syo.api.dto.resp.SessionInfoDTO;
import cn.syo.api.dto.resp.UserChatRespDTO;
import cn.syo.api.response.Response;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * @author syo
 * @description Agent服务Http触发接口
 * @date 2026-10-23 13:04
 */
public interface IAgentService {

    /**
     * 查询所有AgentApp
     * @return AgentApp信息
     */
    Response<List<AgentAppInfoDTO>> queryAllAgentAppInfo();

    /**
     * 根据AppId查询Agent信息
     * @param agentAppId AgentAppId
     * @return 该App对应的Agent信息
     */
    Response<List<AgentInfoDTO>> queryAppAgentInfo(String agentAppId) throws Exception;


    /**
     * 在app-agent-user空间查询用户所有Session
     * @param userSessionDTO app-agent-user空间
     * @return Session信息
     */
    Response<List<SessionInfoDTO>> queryUserSession(UserSessionDTO userSessionDTO);

    /**
     * 列出目录下的子目录，用于前端选择工作目录
     * @param path 绝对路径，为空时从用户主目录开始
     * @return 目录浏览结果
     */
    Response<DirectoryListingDTO> queryDirectories(String path);


    /**
     * 非流式聊天接口
     * @param userSessionDTO 请求参数
     * @return 大模型回答信息
     */
    Response<UserChatRespDTO> chat(UserChatReqDTO userSessionDTO);

    /**
     * 流式聊天接口
     * @param userSessionDTO 请求参数
     * @return 流式对象
     */
    ResponseEntity<SseEmitter> streamChat(@RequestBody UserChatReqDTO userSessionDTO);
}
