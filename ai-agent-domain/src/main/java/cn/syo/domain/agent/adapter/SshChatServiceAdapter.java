package cn.syo.domain.agent.adapter;

import cn.syo.domain.agent.model.entity.ChatCommandEntity;
import cn.syo.domain.agent.model.entity.SshChatCommandEntity;
import cn.syo.domain.agent.model.entity.StreamChatResultEntity;
import cn.syo.domain.agent.model.valobj.ClientSessionVO;
import cn.syo.domain.agent.service.IChatService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class SshChatServiceAdapter implements ISshChatServiceAdapter {

    @Resource
    private IChatService chatService;

    @Override
    public StreamChatResultEntity streamChatWithNewSession(SshChatCommandEntity sshChatCommandEntity) {
        try {
            String appId = sshChatCommandEntity.getAgentAppId();
            String clientId = sshChatCommandEntity.getClientId();
            String agentId = sshChatCommandEntity.getAgentId();

            String sessionId = chatService.createSession(ClientSessionVO.builder()
                    .appId(appId + "-" + agentId)
                    .clientId(clientId)
                    .build());
            sshChatCommandEntity.setSessionId(sessionId);
            return streamChatWithSpecificSession(sshChatCommandEntity);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public StreamChatResultEntity streamChatWithSpecificSession(SshChatCommandEntity sshChatCommandEntity) {
        ChatCommandEntity chatCommandEntity = ChatCommandEntity.builder()
                // 单 Runner 适配：按应用 + 客户端身份定位同一 Runner，模型按轮透传
                .agentAppId("DYN-" + sshChatCommandEntity.getAgentAppId() + "-" + sshChatCommandEntity.getClientId())
                .agentId(sshChatCommandEntity.getAgentId())
                .modelId(sshChatCommandEntity.getModelId())
                .sessionId(sshChatCommandEntity.getSessionId())
                .sessionKey(sshChatCommandEntity.getSessionKey())
                .turnId(sshChatCommandEntity.getTurnId())
                .clientId(sshChatCommandEntity.getClientId())
                .workDir(sshChatCommandEntity.getWorkDir())
                .textList(sshChatCommandEntity.getTextList())
                .fileList(sshChatCommandEntity.getFileList())
                .inlineDataList(sshChatCommandEntity.getInlineDataList())
                .build();

        return chatService.streamChatWithSpecificSession(chatCommandEntity);
    }
}
