package cn.syo.config;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author syo
 * @description 属性自动配置类
 * @date 2026-10-29 02:21
 */
@Configuration
@EnableConfigurationProperties(WebSocketProperties.class)
public class WebSocketAutoConfig {

}
