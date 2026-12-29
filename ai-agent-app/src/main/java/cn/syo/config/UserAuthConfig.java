package cn.syo.config;

import cn.syo.domain.user.model.vo.UserAuthProperties;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Configuration;

/**
 * @author syo
 * @description 认证授权配置类
 * @date 2026-11-08 14:46
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(UserAuthProperties.class)
public class UserAuthConfig implements ApplicationListener<ApplicationReadyEvent> {

    @Resource
    private UserAuthProperties userAuthProperties;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        // 只记录非敏感字段，不输出签名密钥
        log.info("认证授权配置：accessMinutes={}, refreshDays={}, allowRegister={}",
                userAuthProperties.getAccessMinutes(),
                userAuthProperties.getRefreshDays(),
                userAuthProperties.isAllowRegister());
    }
}
