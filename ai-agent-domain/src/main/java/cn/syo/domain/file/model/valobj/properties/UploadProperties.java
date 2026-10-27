package cn.syo.domain.file.model.valobj.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix="app.upload")
@Data
public class UploadProperties {
    private String localDir = "./data/upload";
    private String baseUrl = "";
    private String urlPrefix = "/files";
    private Integer maxSize = 10 * 1024 * 1024;
    private Boolean absoluteUri = true;
}
