package cn.syo.api.model.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * @author syo
 * @description 客户端Agent配置更新响应
 * @date 2026-10-29 09:06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientAgentConfigRespVO {
    private String clientId;
    private String defaultModel;
    private List<String> models;
}