package cn.syo.domain.agent.service.armory.matter.mcp.impl;

/**
 * @author syo
 * @description 生成单个 MCP 初始化失败时的日志说明
 */
final class McpInitFailure {

    private McpInitFailure() {
    }

    /** 没有 cause 时只给异常类型：这类异常文本可能带有含密钥的连接地址。 */
    static String reason(Exception e) {
        Throwable cause = e.getCause();
        return cause == null ? e.getClass().getName() : cause.toString();
    }
}
