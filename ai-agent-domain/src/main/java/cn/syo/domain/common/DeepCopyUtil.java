package cn.syo.domain.common;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;

/**
 * @author syo
 * @description 深拷贝工具
 * @date 2026-11-03 21:55
 */
public final class DeepCopyUtil {

    /** 复用一个 ObjectMapper，创建成本高 */
    private static final ObjectMapper MAPPER = new ObjectMapper()
            // 类以后加字段时，旧 JSON 不至于炸
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private DeepCopyUtil() {}

    public static <T> T copy(T source, Class<T> type) {
        if (source == null) {
            return null;
        }
        try {
            return MAPPER.readValue(MAPPER.writeValueAsBytes(source), type);
        } catch (IOException e) {
            throw new IllegalStateException("深拷贝失败: " + type.getName(), e);
        }
    }
}
