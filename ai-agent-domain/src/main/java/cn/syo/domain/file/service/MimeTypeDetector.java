package cn.syo.domain.file.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.util.Locale;

/**
 * @author syo
 * @description 文件类型探测器
 * @date 2026-10-24 14:07
 */
@Slf4j
@Component
public class MimeTypeDetector {
    /** 读取结果：mime + 建议扩展名 */
    public record Mime(String mimeType, String extension) {}

    /**
     * 服务端需要自己探测文件类型，而不是客户端给
     * @param head 文件字节头（魔数）
     * @param originalFilename 原文件名称
     * @return Mime类型
     */
    public Mime detect(byte[] head, String originalFilename) {

        if (head == null || head.length < 4) {
            return unknown(originalFilename);
        }

        // JPEG: FF D8 FF
        if (u(head[0]) == 0xFF && u(head[1]) == 0xD8 && u(head[2]) == 0xFF) {
            return new Mime("image/jpeg", "jpg");
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (u(head[0]) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') {
            return new Mime("image/png", "png");
        }

        // GIF: GIF87a / GIF89a
        if (head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8') {
            return new Mime("image/gif", "gif");
        }

        // WEBP: RIFF....WEBP
        if (head.length >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') {
            return new Mime("image/webp", "webp");
        }

        // BMP: BM
        if (head[0] == 'B' && head[1] == 'M') {
            return new Mime("image/bmp", "bmp");
        }

        // PDF: %PDF
        if (head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F') {
            return new Mime("application/pdf", "pdf");
        }

        // ZIP 容器（docx/xlsx/pptx 都是）
        if (head[0] == 'P' && head[1] == 'K' && u(head[2]) == 0x03 && u(head[3]) == 0x04) {
            return new Mime("application/zip", "zip");
        }

        // MP4: ftyp
        if (head.length >= 12 && head[4] == 'f' && head[5] == 't' && head[6] == 'y' && head[7] == 'p') {
            return new Mime("video/mp4", "mp4");
        }

        return unknown(originalFilename);
    }

    private Mime unknown(String filename) {
        String ext = extOf(filename);
        return new Mime("application/octet-stream", ext.isEmpty() ? "bin" : ext);
    }

    /**
     * @param filename 文件全名
     * @return 扩展名
     */
    private static String extOf(String filename) {
        if (filename == null) return "";
        int i = filename.lastIndexOf('.');
        return i < 0 || i == filename.length() - 1
                ? ""
                : filename.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private static int u(byte b) { return b & 0xFF; }
}
