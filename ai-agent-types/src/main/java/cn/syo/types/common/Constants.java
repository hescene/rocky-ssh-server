package cn.syo.types.common;

public class Constants {

    public final static String SPLIT = ",";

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
