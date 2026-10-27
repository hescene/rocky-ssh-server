package cn.syo.config;

import cn.syo.domain.agent.model.valobj.properties.WebSocketProperties;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(WebSocketProperties.class)
public class WebSocketAutoConfig {

}
