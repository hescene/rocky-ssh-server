package cn.syo.config;

import cn.syo.domain.file.model.valobj.properties.UploadProperties;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Configuration;
import jakarta.annotation.Resource;

/**
 * @author syo
 * @description 文件上传自动配置类
 * @date 2026-10-24 14:16
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(UploadProperties.class)
public class UploadAutoConfig implements ApplicationListener<ApplicationReadyEvent> {

    @Resource
    UploadProperties uploadProperties;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        log.info("ℹ️ uploadProperty: {}", uploadProperties);
    }
}