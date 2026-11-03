package cn.syo.domain.client.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientAgentModelsDTO {
    String clientId;
    String defaultModel = null;
    List<String> models = new ArrayList<>();
}
