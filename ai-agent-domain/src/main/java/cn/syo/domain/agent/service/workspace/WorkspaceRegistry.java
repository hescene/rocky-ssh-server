package cn.syo.domain.agent.service.workspace;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * @author syo
 * @description 会话工作目录注册表：记录每个 session 选定的工具根目录，未指定时回退到默认目录
 */
@Slf4j
@Component
public class WorkspaceRegistry {

    /** 工具 ToolContext 中携带工作目录的 key */
    public static final String TOOL_CONTEXT_KEY = "workDir";

    /** LlmRequest.config().labels 中携带工作目录的 key */
    public static final String LABEL_KEY = "ai.agent.workDir";

    /** 默认工作目录名，位于当前系统用户目录下 */
    public static final String DEFAULT_DIR_NAME = "rocky-ssh-server-workspace";

    private final ConcurrentMap<String, Path> sessionWorkspaces = new ConcurrentHashMap<>();

    public void set(String sessionId, String workDir) {
        sessionWorkspaces.put(sessionId, resolve(workDir));
    }

    public Optional<Path> get(String sessionId) {
        return Optional.ofNullable(sessionWorkspaces.get(sessionId));
    }

    public Path getOrDefault(String sessionId) {
        return get(sessionId).orElseGet(WorkspaceRegistry::defaultRoot);
    }

    /**
     * 默认工作目录，不存在时自动创建
     */
    public static Path defaultRoot() {
        Path root = Paths.get(System.getProperty("user.home"), DEFAULT_DIR_NAME)
                .toAbsolutePath()
                .normalize();
        try {
            Files.createDirectories(root);
            return root;
        } catch (IOException e) {
            throw new IllegalStateException("无法创建默认工作目录: " + root, e);
        }
    }

    /**
     * 校验并规范化前端传入的工作目录：必须是已存在的绝对路径，且不能是文件系统根目录
     */
    public static Path resolve(String raw) {
        if (raw == null || raw.isBlank()) {
            return defaultRoot();
        }
        Path path;
        try {
            path = Paths.get(raw);
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("工作目录不合法: " + raw);
        }
        if (!path.isAbsolute()) {
            throw new IllegalArgumentException("工作目录必须是绝对路径: " + raw);
        }
        path = path.normalize();
        if (path.getParent() == null) {
            throw new IllegalArgumentException("不能使用文件系统根目录作为工作目录: " + raw);
        }
        if (!Files.isDirectory(path)) {
            throw new IllegalArgumentException("工作目录不存在或不是目录: " + raw);
        }
        try {
            return path.toRealPath();
        } catch (IOException e) {
            throw new IllegalArgumentException("无法访问工作目录: " + raw);
        }
    }

    /**
     * 从工具调用上下文解析根目录，缺失或非法时回退默认目录
     */
    public static Path rootOf(ToolContext toolContext) {
        Object value = toolContext == null ? null : toolContext.getContext().get(TOOL_CONTEXT_KEY);
        if (value instanceof String workDir && !workDir.isBlank()) {
            try {
                return resolve(workDir);
            } catch (IllegalArgumentException e) {
                log.warn("⚠️ 工具工作目录不可用，回退默认目录: {}", e.getMessage());
            }
        }
        return defaultRoot();
    }
}
