package cn.syo.api.model.req;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserChatReqDTO {
    String appId;
    String agentId;
    String userId;
    String sessionId;
    Boolean stream;
    List<String> texts;
    List<File> files;
    // 工作目录，绝对路径；为空时使用默认目录
    String workDir;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class File {
        String key;
        String mimeType;
    }
}
