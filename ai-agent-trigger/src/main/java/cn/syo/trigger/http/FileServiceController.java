package cn.syo.trigger.http;

import cn.syo.api.IAgentService;
import cn.syo.api.IFileService;
import cn.syo.api.dto.resp.FileUploadRespDTO;
import cn.syo.api.response.Response;
import cn.syo.domain.file.model.entity.UploadResultEntity;
import cn.syo.domain.file.service.IFilesUploadService;
import cn.syo.types.enums.ResponseCode;
import io.jsonwebtoken.lang.Collections;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.Resource;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/ai-agent/api/v1/")
@CrossOrigin(origins = "*")
public class FileServiceController implements IFileService {

    @Resource
    private IFilesUploadService filesUploadService;

    @RequestMapping(value = "/upload_file", method = RequestMethod.POST, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Override
    public Response<List<FileUploadRespDTO>> uploadFile(List<MultipartFile> files) {
        if (Collections.isEmpty(files)) {
            return Response.<List<FileUploadRespDTO>>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(java.util.Collections.emptyList())
                    .build();
        }

        try {
            if (files.size() > 9) {
                throw new Exception("❌ 一次性上传文件过多，一次最多上传9个文件!");
            }

            Long size = files.stream().map(MultipartFile::getSize).reduce(0L, Long::sum);

            if (size > 9 * 10 * 1024 * 1024) {
                throw new Exception("❌ 一次性上传文件过大，一次最多上传90M!");
            }

            List<UploadResultEntity> store = filesUploadService.store(files);
            List<FileUploadRespDTO> fileList = store.stream().map(x -> FileUploadRespDTO.builder()
                        .fileUri(x.getFileUri())
                        .mimeType(x.getMimeType())
                        .key(x.getKey())
                        .originalFileName(x.getOriginalFileName())
                        .size(x.getSize())
                        .height(x.getHeight())
                        .wide(x.getWide())
                        .build())
                    .toList();

            return Response.<List<FileUploadRespDTO>>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(fileList)
                    .build();

        } catch (Exception e) {
            return Response.<List<FileUploadRespDTO>>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info(e.getMessage())
                    .data(java.util.Collections.emptyList())
                    .build();
        }
    }
}
