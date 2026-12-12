package cn.syo.api;

import cn.syo.api.model.req.SshChatReqDTO;
import cn.syo.api.model.req.ClientSessionReqDTO;
import cn.syo.api.model.resp.AgentAppInfoVO;
import cn.syo.api.model.resp.AgentInfoVO;
import cn.syo.api.model.resp.DirectoryListingVO;
import cn.syo.api.model.resp.SessionInfoRespVO;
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
    Response<List<AgentAppInfoVO>> queryAllAgentAppInfo();

    /**
     * 根据AppId查询Agent信息
     * @param agentAppId AgentAppId
     * @return 该App对应的Agent信息
     */
    Response<List<AgentInfoVO>> queryAppAgentInfo(String agentAppId) throws Exception;

    /**
     * 在app-agent-user空间查询用户所有Session
     * @param clientSessionReqDTO app-agent-user空间
     * @return Session信息
     */
    Response<List<SessionInfoRespVO>> queryClientSession(ClientSessionReqDTO clientSessionReqDTO);


    Response<Boolean> removeClientSession(String appId, String agentId, String clientId, String sessionId);

    /**
     * 列出目录下的子目录，用于前端选择工作目录
     * @param path 绝对路径，为空时从用户主目录开始
     * @return 目录浏览结果
     */
    Response<DirectoryListingVO> queryDirectories(String path);

    /**
     * 流式聊天接口
     * @param sshChatReqDTO SSH客户端流式聊天请求
     * @return 流式聊天返回对象
     */
    ResponseEntity<SseEmitter> streamChat(@RequestBody SshChatReqDTO sshChatReqDTO);
}
