package cn.syo.api;

import cn.syo.api.model.resp.FileUploadRespVO;
import cn.syo.api.response.Response;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @author syo
 * @description 文件操作接口
 * @date 2026-10-24 16:32
 */
public interface IFileService {

    /**
     * 上传文件
     * @param files 文件元信息
     * @return 文件存储结果
     */
    Response<List<FileUploadRespVO>> uploadFile(List<MultipartFile> files);
}
