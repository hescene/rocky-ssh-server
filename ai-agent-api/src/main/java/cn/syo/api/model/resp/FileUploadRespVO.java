package cn.syo.api.model.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author syo
 * @description 文件上传结果
 * @date 2026-10-23 13:26
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FileUploadRespVO {
    // 文件引用
    private String fileUri;

    // MimeType（由服务端判定的）
    private String mimeType;

    // 存储Key（生产环境存储的Key）
    private String key;

    // 原始文件名（非路径名）
    private String originalFileName;

    // 字节数
    private Long size;

    // 图片宽高（可选）
    private Integer height;
    private Integer wide;
}
