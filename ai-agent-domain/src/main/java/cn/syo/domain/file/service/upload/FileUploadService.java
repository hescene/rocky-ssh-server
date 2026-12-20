package cn.syo.domain.file.service.upload;

import ch.qos.logback.core.util.StringUtil;
import cn.syo.domain.file.model.entity.UploadResultEntity;
import cn.syo.domain.file.model.valobj.properties.UploadProperties;
import cn.syo.domain.file.service.IFilesUploadService;
import cn.syo.domain.file.service.MimeTypeDetector;
import cn.syo.domain.file.service.PdfTextExtractor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * @author syo
 * @description 文件上传服务
 * @date 2026-10-24 15:50
 */
@Slf4j
@Service
public class FileUploadService implements IFilesUploadService {

    // 按照日期分文件夹
    private static final DateTimeFormatter DATE_DIR = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    // 白名单
    private static final Set<String> ALLOWED_MIME = Set.of(
        "image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp",
        "application/pdf"
    );

    @jakarta.annotation.Resource
    private UploadProperties uploadProperties;

    @jakarta.annotation.Resource
    private MimeTypeDetector mimeTypeDetector;

    @jakarta.annotation.Resource
    private PdfTextExtractor pdfTextExtractor;

    @Override
    public List<UploadResultEntity> store(List<MultipartFile> files) throws Exception {
        if (io.jsonwebtoken.lang.Collections.isEmpty(files)) {
            return Collections.emptyList();
        }

        ArrayList<UploadResultEntity> result = new ArrayList<>();
        for (var file : files) {
            UploadResultEntity uploadResultEntity = storeOneFile(file);
            result.add(uploadResultEntity);
        }
        return result;
    }

    @Override
    public Resource load(String key) throws Exception {
        Path root = Paths.get(uploadProperties.getLocalDir()).toAbsolutePath().normalize();
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root) || !Files.isRegularFile(target)) {
            throw new Exception("❌ 文件不存在!");
        }
        return new FileSystemResource(target);
    }

    @Override
    public boolean exists(String key) {
        return Files.isRegularFile(Paths.get(uploadProperties.getLocalDir()).resolve(key).normalize());
    }

    @Override
    public String extractPdfText(String key) throws Exception {
        Resource resource = load(key);
        try (InputStream in = resource.getInputStream()) {
            return pdfTextExtractor.extract(in.readAllBytes());
        }
    }

    public UploadResultEntity storeOneFile(MultipartFile file) throws Exception {
        // 1. 基础校验
        if (file == null || file.isEmpty()) {
            throw new Exception("❌ 文件为空");
        }

        // 2. 文件大小校验
        if (file.getSize() > uploadProperties.getMaxSize()) {
            throw new Exception("❌ 文件超过最大大小限制: " + uploadProperties.getMaxSize());
        }

        // 3. 获取文件名
        String originalFileName = StringUtils.cleanPath(StringUtil.isNullOrEmpty(file.getOriginalFilename()) ? "unnamed" : file.getOriginalFilename());

        // 4. 获取mime类型
        int headerSize = 16;
        byte[] buffer = readFileHead(file, headerSize);
        MimeTypeDetector.Mime mime = mimeTypeDetector.detect(buffer, originalFileName);

        if (!ALLOWED_MIME.contains(mime.mimeType())) {
            throw new Exception("❌ 不支持的文件类型!");
        }

        // 5. 生成真实存储路径（root + datePath + fileName）
        // 其中key = datePath + fileName
        String datePath = LocalDate.now().format(DATE_DIR);
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + mime.extension();
        String key = datePath + "/" + fileName;

        // root目录，其中去除./ ../等非法目录跳转 防止目录穿透
        Path root = Paths.get(uploadProperties.getLocalDir()).toAbsolutePath().normalize();
        Path realStoragePath = root.resolve(key).normalize();

        // 再次防止目录穿透
        if (!realStoragePath.startsWith(root)) {
            throw new Exception("❌ 非法路径!");
        }

        // 6. 存储
        try {
            Files.createDirectories(realStoragePath.getParent());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, realStoragePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new Exception("❌ 文件保存失败!");
        }

        // 7. 生成可直接访问的uri
        String fileUri = buildFileUri(key);

        return UploadResultEntity.builder()
                .fileUri(fileUri)
                .originalFileName(originalFileName)
                .mimeType(mime.mimeType())
                .key(key)
                .size(file.getSize())
                .build();
    }

    /**
     * 生成前端可字节访问的地址（非真实存储地址）
     * @param key 文件标识
     * @return fileUri
     */
    private String buildFileUri(String key) {

        // 如果配置是相对路径则返回 prefix + key
        // baseUrl前端拼接
        String path = uploadProperties.getUrlPrefix() + "/" + key;
        if (!uploadProperties.getAbsoluteUri()) {
            return path;                                  // 相对路径，前端配合 baseURL
        }

        // 如果配置的是绝对路径则由服务端拼baseUrl
        String base = uploadProperties.getBaseUrl();
        if (!StringUtils.hasText(base)) {
            return path;
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) + path : base + path;
    }

    /**
     * 读取文件前n个字节
     * @param file 文件
     * @param n n
     * @return 字节数组
     * @throws Exception IOException
     */
    private static byte[] readFileHead(MultipartFile file, int n) throws Exception {
        try (InputStream in = file.getInputStream()) {
            byte[] buffer = new byte[n];
            int read = in.readNBytes(buffer, 0, n);
            return read == n ? buffer : Arrays.copyOf(buffer, read);
        } catch (IOException e) {
            throw new Exception("❌ 读取文件失败!");
        }
    }
}
