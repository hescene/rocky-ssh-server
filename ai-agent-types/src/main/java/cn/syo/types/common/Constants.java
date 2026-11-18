package cn.syo.types.common;

public class Constants {
    /* Redis Key */
    public static class RedisKey {
        public static final String STRATEGY_AWARD_KEY = "llm_market:strategy:award_key";
        public static final String STRATEGY_RATE_RANGE_KEY = "llm_market:strategy:rate_range_key";
        public static final String STRATEGY_RATE_TABLE_KEY = "llm_market:strategy:rate_table_key";
    }

    public final static String SPLIT = ",";
    public final static String SEMICOLON = ";";
    public final static String COLON = ":";

    /* 抽奖策略模型 */
    public enum StrategyRuleModel {
        RULE_WEIGHT("rule_weight");

        private final String strategyRuleModelId;
        StrategyRuleModel(String strategyRuleModelId) {
            this.strategyRuleModelId = strategyRuleModelId;
        }

        public String ruleModelId() {
            return strategyRuleModelId;
        }
    }

    public static class ArmoryStrategy {
        public final static String ALL = "all";
        public final static String MAIN = "main";
    }

    public enum ToolMcpCreateServiceType {
        LOCAL,
        SSE,
        STDIO,
        STREAM_HTTP;
    }

    public static class FrameType {
        public final static String SPRING_AI = "SpringAi";
        public final static String LANG_CHAIN = "LangChain";
    }

    public static class WorkFlowType {
        public final static String SEQUENTIAL = "sequential";
        public final static String LOOP = "loop";
        public final static String Parallel = "parallel";
    }

    public static class SkillOriginType {
        public final static String DIR = "dir";
        public final static String RESOURCE = "resource";
    }
}
