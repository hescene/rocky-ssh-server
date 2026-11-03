package cn.syo.domain.client.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientAgentModelConfigEntity {
    private String clientId;
    private String defaultModel;
    private String models;
}
