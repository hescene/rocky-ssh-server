package cn.syo.domain.agent.service.tool;

/**
 * @author syo
 * @description 工具调用失败：code 会原样回给模型（client_offline / timeout / cancelled）
 */
public class ToolCallFailure extends RuntimeException {

    private final String code;

    public ToolCallFailure(String code) {
        super(code);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
