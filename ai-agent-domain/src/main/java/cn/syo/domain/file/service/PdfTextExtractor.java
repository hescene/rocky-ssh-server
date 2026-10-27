package cn.syo.domain.file.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

/**
 * @author syo
 * @description PDF文本抽取器
 * @date 2026-10-24 18:35
 */
@Slf4j
@Component
public class PdfTextExtractor {

    /** 单次抽取的最大字符数，避免超出模型上下文 */
    private static final int MAX_CHARS = 100_000;

    /**
     * 抽取PDF中的全部文本
     * @param bytes PDF文件字节
     * @return 文本内容，扫描件等无文字层时返回空串
     */
    public String extract(byte[] bytes) throws Exception {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            String text = new PDFTextStripper().getText(document).trim();
            if (text.length() <= MAX_CHARS) {
                return text;
            }
            log.warn("⚠️ PDF文本超长已截断，原始长度:{}，上限:{}", text.length(), MAX_CHARS);
            return text.substring(0, MAX_CHARS) + "\n...(内容过长，已截断)";
        }
    }
}
