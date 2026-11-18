package cn.syo.domain.common;

import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Properties;

public class CommonTools {

    private static final String LOCAL_FILE = "/local.properties";
    private static final Properties LOCAL = load();

    private static Properties load() {
        Properties props = new Properties();
        try (InputStream in = CommonTools.class.getResourceAsStream(LOCAL_FILE)) {
            if (in != null) {
                props.load(in);
            }
        }
        catch (IOException e) {
            throw new IllegalStateException("读取 " + LOCAL_FILE + " 失败", e);
        }
        return props;
    }

    /**
     * 先读环境变量，读不到再读 classpath 上的 local.properties。 环境变量优先，方便 CI / 生产覆盖本地文件。
     */
    public static String requireEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            value = LOCAL.getProperty(name);
        }
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("找不到配置 " + name + "：请设置同名环境变量，或在 local.properties 中配置");
        }
        return value;
    }

    public static String join(String a, String b) {
        return a + "-" + b;
    }

    /**
     * RedisKey拼接
     * @param args 拼接字符串
     * @return redis key结果
     */
    public static String redisKeyJoin(String... args) {
        StringBuilder sb = new StringBuilder();
        for (String key : args) {
            if (!StringUtils.isEmpty(key)) {
                sb.append(key);
                sb.append(":");
            }
        }
        if (!sb.isEmpty()) {
            sb.deleteCharAt(sb.length() - 1);
        }
        return sb.toString();
    }
}
