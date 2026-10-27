package cn.syo.domain.agent.service.armory.matter.mcp.server;

import cn.syo.domain.agent.service.workspace.WorkspaceRegistry;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * @author syo
 * @description 本地文件Mcp服务，提供文件、目录的读写工具；所有路径限制在当前会话的工作目录内，防止越权访问
 * @date 2026-10-24 20:30
 */
@Slf4j
@Service
public class FileToolService {

    /** 单次读取的最大字节数 */
    private static final long MAX_READ_BYTES = 1024 * 1024;

    /** 单次列目录返回的最大条目数 */
    private static final int MAX_LIST_ENTRIES = 500;

    @Tool(description = "读取文本文件内容（UTF-8），路径为相对工作目录的相对路径，单个文件最大1MB")
    public FileToolResponse readFile(PathRequest request, ToolContext toolContext) {
        try {
            Path root = WorkspaceRegistry.rootOf(toolContext);
            Path path = resolve(root, request.getPath());
            if (!Files.isRegularFile(path)) {
                return FileToolResponse.fail("文件不存在或不是普通文件: " + request.getPath());
            }
            long size = Files.size(path);
            if (size > MAX_READ_BYTES) {
                return FileToolResponse.fail("文件过大(" + size + " 字节)，超过读取上限 " + MAX_READ_BYTES + " 字节");
            }
            FileToolResponse response = FileToolResponse.ok("读取成功");
            response.setContent(Files.readString(path, StandardCharsets.UTF_8));
            log.info("✅ 成功调用工具 {readFile} path: {}", relative(root, path));
            return response;
        } catch (Exception e) {
            log.info("❌ 调用工具 {readFile} 失败: {}", e.getMessage());
            return FileToolResponse.fail("读取失败: " + e.getMessage());
        }
    }

    @Tool(description = "写入文本文件（UTF-8），父目录不存在时自动创建；append为true时追加到末尾，否则覆盖原内容")
    public FileToolResponse writeFile(WriteFileRequest request, ToolContext toolContext) {
        try {
            Path root = WorkspaceRegistry.rootOf(toolContext);
            Path path = resolve(root, request.getPath());
            if (Files.isDirectory(path)) {
                return FileToolResponse.fail("目标是目录，无法写入: " + request.getPath());
            }
            Files.createDirectories(path.getParent());
            String content = request.getContent() == null ? "" : request.getContent();
            if (Boolean.TRUE.equals(request.getAppend())) {
                Files.writeString(path, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } else {
                Files.writeString(path, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            }
            log.info("✅ 成功调用工具 {writeFile} path: {}", relative(root, path));
            return FileToolResponse.ok("写入成功: " + relative(root, path));
        } catch (Exception e) {
            log.info("❌ 调用工具 {writeFile} 失败: {}", e.getMessage());
            return FileToolResponse.fail("写入失败: " + e.getMessage());
        }
    }

    @Tool(description = "列出目录下的文件和子目录（不递归），path为空时列出工作根目录")
    public FileToolResponse listDirectory(PathRequest request, ToolContext toolContext) {
        try {
            Path root = WorkspaceRegistry.rootOf(toolContext);
            Path path = resolve(root, request.getPath());
            if (!Files.isDirectory(path)) {
                return FileToolResponse.fail("目录不存在: " + request.getPath());
            }
            List<FileEntry> entries = new ArrayList<>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
                for (Path child : stream) {
                    if (entries.size() >= MAX_LIST_ENTRIES) {
                        break;
                    }
                    entries.add(toEntry(root, child));
                }
            }
            // 目录在前，同类按名称排序
            entries.sort(Comparator.comparing((FileEntry entry) -> !"directory".equals(entry.getType()))
                    .thenComparing(FileEntry::getName));
            FileToolResponse response = FileToolResponse.ok("共 " + entries.size() + " 项");
            response.setEntries(entries);
            log.info("✅ 成功调用工具 {listDirectory} path: {}", relative(root, path));
            return response;
        } catch (Exception e) {
            log.info("❌ 调用工具 {listDirectory} 失败: {}", e.getMessage());
            return FileToolResponse.fail("列出目录失败: " + e.getMessage());
        }
    }

    @Tool(description = "创建目录，父目录不存在时一并创建")
    public FileToolResponse createDirectory(PathRequest request, ToolContext toolContext) {
        try {
            Path root = WorkspaceRegistry.rootOf(toolContext);
            Path path = resolve(root, request.getPath());
            if (Files.isRegularFile(path)) {
                return FileToolResponse.fail("已存在同名文件: " + request.getPath());
            }
            Files.createDirectories(path);
            log.info("✅ 成功调用工具 {createDirectory} path: {}", relative(root, path));
            return FileToolResponse.ok("目录已创建: " + relative(root, path));
        } catch (Exception e) {
            log.info("❌ 调用工具 {createDirectory} 失败: {}", e.getMessage());
            return FileToolResponse.fail("创建目录失败: " + e.getMessage());
        }
    }

    @Tool(description = "删除文件或空目录；非空目录不会删除")
    public FileToolResponse deletePath(PathRequest request, ToolContext toolContext) {
        try {
            Path root = WorkspaceRegistry.rootOf(toolContext);
            Path path = resolve(root, request.getPath());
            if (path.equals(root)) {
                return FileToolResponse.fail("不允许删除工作根目录");
            }
            if (!Files.exists(path)) {
                return FileToolResponse.fail("路径不存在: " + request.getPath());
            }
            if (Files.isDirectory(path)) {
                try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
                    if (stream.iterator().hasNext()) {
                        return FileToolResponse.fail("目录非空，无法删除: " + request.getPath());
                    }
                }
            }
            Files.delete(path);
            log.info("✅ 成功调用工具 {deletePath} path: {}", relative(root, path));
            return FileToolResponse.ok("已删除: " + relative(root, path));
        } catch (Exception e) {
            log.info("❌ 调用工具 {deletePath} 失败: {}", e.getMessage());
            return FileToolResponse.fail("删除失败: " + e.getMessage());
        }
    }

    @Tool(description = "查看文件或目录的信息：类型、大小、最后修改时间")
    public FileToolResponse getFileInfo(PathRequest request, ToolContext toolContext) {
        try {
            Path root = WorkspaceRegistry.rootOf(toolContext);
            Path path = resolve(root, request.getPath());
            if (!Files.exists(path)) {
                return FileToolResponse.fail("路径不存在: " + request.getPath());
            }
            FileToolResponse response = FileToolResponse.ok("查询成功");
            response.setEntries(List.of(toEntry(root, path)));
            log.info("✅ 成功调用工具 {getFileInfo} path: {}", relative(root, path));
            return response;
        } catch (Exception e) {
            log.info("❌ 调用工具 {getFileInfo} 失败: {}", e.getMessage());
            return FileToolResponse.fail("查询失败: " + e.getMessage());
        }
    }

    /**
     * 解析为根目录内的绝对路径，越界（含 ../ 和软链接跳出）直接拒绝
     */
    private Path resolve(Path rootDir, String path) throws IOException {
        Path target = (path == null || path.isBlank()) ? rootDir : rootDir.resolve(path).normalize();
        if (!target.startsWith(rootDir)) {
            throw new IllegalArgumentException("路径超出工作目录范围: " + path);
        }
        // 已存在的路径再校验真实路径，防止通过软链接访问根目录之外
        if (Files.exists(target) && !target.toRealPath().startsWith(rootDir.toRealPath())) {
            throw new IllegalArgumentException("路径超出工作目录范围: " + path);
        }
        return target;
    }

    private String relative(Path rootDir, Path path) {
        String relative = rootDir.relativize(path).toString();
        return relative.isEmpty() ? "." : relative;
    }

    private FileEntry toEntry(Path rootDir, Path path) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
        FileEntry entry = new FileEntry();
        entry.setName(path.getFileName() == null ? "." : path.getFileName().toString());
        entry.setPath(relative(rootDir, path));
        entry.setType(attributes.isDirectory() ? "directory" : "file");
        entry.setSize(attributes.isDirectory() ? null : attributes.size());
        entry.setLastModified(Instant.ofEpochMilli(attributes.lastModifiedTime().toMillis()).toString());
        return entry;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class PathRequest {
        @JsonProperty(required = true, value = "path")
        @JsonPropertyDescription("相对工作根目录的路径，如 notes/todo.md；空字符串表示根目录")
        private String path;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WriteFileRequest {
        @JsonProperty(required = true, value = "path")
        @JsonPropertyDescription("相对工作根目录的文件路径，如 notes/todo.md")
        private String path;

        @JsonProperty(required = true, value = "content")
        @JsonPropertyDescription("要写入的文本内容")
        private String content;

        @JsonProperty(value = "append")
        @JsonPropertyDescription("是否追加写入，默认false表示覆盖")
        private Boolean append;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FileEntry {
        @JsonProperty(value = "name")
        @JsonPropertyDescription("文件或目录名")
        private String name;

        @JsonProperty(value = "path")
        @JsonPropertyDescription("相对工作根目录的路径")
        private String path;

        @JsonProperty(value = "type")
        @JsonPropertyDescription("类型：file 或 directory")
        private String type;

        @JsonProperty(value = "size")
        @JsonPropertyDescription("文件大小，字节；目录为空")
        private Long size;

        @JsonProperty(value = "lastModified")
        @JsonPropertyDescription("最后修改时间，ISO-8601")
        private String lastModified;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FileToolResponse {
        @JsonProperty(required = true, value = "success")
        @JsonPropertyDescription("是否执行成功")
        private Boolean success;

        @JsonProperty(required = true, value = "message")
        @JsonPropertyDescription("执行结果说明或失败原因")
        private String message;

        @JsonProperty(value = "content")
        @JsonPropertyDescription("读取到的文件内容")
        private String content;

        @JsonProperty(value = "entries")
        @JsonPropertyDescription("目录条目或文件信息")
        private List<FileEntry> entries;

        public static FileToolResponse ok(String message) {
            FileToolResponse response = new FileToolResponse();
            response.setSuccess(true);
            response.setMessage(message);
            return response;
        }

        public static FileToolResponse fail(String message) {
            FileToolResponse response = new FileToolResponse();
            response.setSuccess(false);
            response.setMessage(message);
            return response;
        }
    }

}
