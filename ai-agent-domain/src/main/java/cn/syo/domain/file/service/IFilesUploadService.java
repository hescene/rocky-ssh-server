package cn.syo.domain.file.service;

import cn.syo.domain.file.model.entity.UploadResultEntity;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @author syo
 * @description 文件上传接口
 * @date 2026-10-24 14:29
 */
public interface IFilesUploadService {

    /**
     * 文件上传
     * @param files 文件元信息
     * @return 上传结果
     */
    List<UploadResultEntity> store(List<MultipartFile> files) throws Exception;

    /**
     * 文件加载
     * @param key 由服务器签发的文件唯一key，用于查询和校验
     * @return Java资源
     */
    Resource load(String key) throws Exception;

    /**
     * 判断文件是否存在
     * @param key 文件Key
     * @return 是否存在
     */
    boolean exists(String key);

    /**
     * 抽取PDF文件的文本内容
     * @param key 文件Key
     * @return 文本内容，扫描件等无文字层时返回空串
     */
    String extractPdfText(String key) throws Exception;
}
