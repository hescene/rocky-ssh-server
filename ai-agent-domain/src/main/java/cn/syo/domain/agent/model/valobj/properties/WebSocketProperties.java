package cn.syo.domain.agent.model.valobj.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "ai.agent.ws")
public class WebSocketProperties {
    /** WebSocket 端点路径，客户端会连 ws://host:port + 这个路径 */
    private String path = "/ws/agent";

    /** 握手 token，客户端通过 ?token=xxx 传入 */
    private String token;

    /** 心跳间隔（秒） */
    private int heartbeatSeconds = 25;

    /** 多久收不到 pong 就判定连接已死（秒） */
    private int idleTimeoutSeconds = 60;

    /** 服务端等待客户端 tool_result 的上限（秒），必须大于客户端的执行超时 */
    private int callTimeoutSeconds = 180;

    /** 单条命令允许回传的最大字符数，超出由服务端截断 */
    private int maxOutputChars = 1_000_000;
}