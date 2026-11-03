package cn.syo.domain.agent.adapter;

import cn.syo.domain.agent.model.entity.SshChatCommandEntity;
import cn.syo.domain.agent.model.entity.StreamChatResultEntity;

/**
 * @author syo
 * @description SSH Agent适配器接口
 * @date 2026-11-04 01:37
 */
public interface ISshChatServiceAdapter {
    StreamChatResultEntity streamChatWithNewSession(SshChatCommandEntity chatCommandEntity);

    StreamChatResultEntity streamChatWithSpecificSession(SshChatCommandEntity chatCommandEntity);
}
