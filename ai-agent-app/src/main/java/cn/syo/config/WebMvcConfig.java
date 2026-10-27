package cn.syo.config;

import cn.syo.domain.file.model.valobj.properties.UploadProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final UploadProperties props;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // /files/**  ->  file:/data/upload/
        registry.addResourceHandler(props.getUrlPrefix() + "/**")
                .addResourceLocations("file:" + props.getLocalDir() + "/")
                // 只做预览，禁止目录列举
                .setCacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofDays(30)));
    }
}
