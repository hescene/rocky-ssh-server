package cn.syo.api.dto.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description Agent App信息
 * @date 2026-10-23 13:05
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentAppInfoDTO {
    String name;
    String id;
    String desc;
}
