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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * @author syo
 * @description 本地终端Mcp服务，在当前会话的工作目录内执行命令；命令不经过shell，拦截危险命令、危险参数和越界路径
 * @date 2026-10-24 21:00
 */
@Slf4j
@Service
public class TerminalToolService {

    /** 默认超时时间，秒 */
    private static final int DEFAULT_TIMEOUT_SECONDS = 30;

    /** 最大超时时间，秒 */
    private static final int MAX_TIMEOUT_SECONDS = 120;

    /** 返回给模型的最大输出字节数 */
    private static final int MAX_OUTPUT_BYTES = 20 * 1024;

    /** 进程结束后等待输出读取完毕的时间，毫秒 */
    private static final long OUTPUT_DRAIN_MILLIS = 2000;

    /** 父进程 PATH 不可用时的兜底 PATH */
    private static final String DEFAULT_PATH = "/usr/local/bin:/opt/homebrew/bin:/usr/bin:/bin:/usr/sbin:/sbin";

    /** 危险命令黑名单 */
    private static final Set<String> BLOCKED_COMMANDS = Set.of(
            // 删除、破坏数据
            "rm", "rmdir", "unlink", "shred", "srm", "dd", "truncate", "fdisk", "diskutil", "hdiutil", "newfs",
            // 提权、权限修改、系统管理
            "sudo", "su", "doas", "chmod", "chown", "chgrp", "chflags", "passwd", "visudo", "security",
            "launchctl", "systemctl", "service", "crontab", "at", "shutdown", "reboot", "halt", "poweroff",
            "kill", "killall", "pkill", "mount", "umount", "chroot", "csrutil", "spctl", "nvram", "pmset",
            "systemsetup", "networksetup", "scutil", "defaults", "osascript", "open",
            // 网络传输，防止数据外传
            "curl", "wget", "nc", "ncat", "netcat", "telnet", "ssh", "scp", "sftp", "ftp", "rsync",
            // shell、解释器、可执行命令的编辑器：能执行任意代码，放行等于黑名单失效
            "sh", "bash", "zsh", "fish", "dash", "ksh", "csh", "tcsh",
            "node", "deno", "bun", "awk", "gawk", "nawk", "mawk", "expect", "java", "jshell", "groovy",
            "swift", "tclsh", "wish", "r", "rscript", "vi", "vim", "nvim", "ex", "ed", "emacs",
            // 包装命令：可间接执行其他命令
            "env", "xargs", "nohup", "nice", "timeout", "time", "exec", "eval", "command", "builtin",
            "watch", "script", "screen", "tmux", "parallel", "caffeinate", "arch", "sandbox-exec",
            "stdbuf", "setsid", "flock", "lldb", "gdb", "dtrace"
    );

    /** 危险命令前缀，覆盖带版本号的变体，如 python3.14、mkfs.ext4 */
    private static final List<String> BLOCKED_COMMAND_PREFIXES = List.of(
            "python", "pypy", "perl", "ruby", "php", "lua", "mkfs"
    );

    /** 危险参数黑名单：这些参数能让普通命令删除文件或执行任意命令 */
    private static final Map<String, Set<String>> BLOCKED_ARGS = Map.of(
            "find", Set.of("-exec", "-execdir", "-ok", "-okdir", "-delete"),
            "git", Set.of("-c", "--config-env", "--exec-path", "--upload-pack", "--receive-pack"),
            "tar", Set.of("-I", "--to-command", "--use-compress-program", "--checkpoint-action",
                    "--info-script", "--new-volume-script"),
            "zip", Set.of("-TT", "--unzip-command"),
            "rg", Set.of("--pre")
    );

    @Tool(description = "在当前工作目录内执行一条命令，返回退出码和输出（stdout与stderr合并）。"
            + "命令不经过shell：管道、重定向、&&、通配符、环境变量展开等shell语法都不可用；command只能是命令名，参数逐个放入args。"
            + "删除、提权、网络传输、shell与脚本解释器等危险命令会被拒绝，路径参数不能超出工作目录")
    public CommandResponse executeCommand(CommandRequest request, ToolContext toolContext) {
        List<String> args = request.getArgs() == null ? List.of() : request.getArgs();
        String commandLine = request.getCommand() + (args.isEmpty() ? "" : " " + String.join(" ", args));
        Process process = null;
        try {
            Path root = WorkspaceRegistry.rootOf(toolContext);
            Path workDir = resolveWorkDir(root, request.getWorkDir());
            Path executable = checkCommand(request.getCommand(), args, root, workDir);
            int timeout = timeoutOf(request.getTimeoutSeconds());

            List<String> fullCommand = new ArrayList<>();
            fullCommand.add(executable.toString());
            fullCommand.addAll(args);
            ProcessBuilder builder = new ProcessBuilder(fullCommand)
                    .directory(workDir.toFile())
                    .redirectErrorStream(true);
            sanitizeEnvironment(builder.environment(), root);

            long start = System.currentTimeMillis();
            process = builder.start();
            // 不提供标准输入，避免 cat 等命令一直等待输入直到超时
            process.getOutputStream().close();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            AtomicBoolean truncated = new AtomicBoolean(false);
            Thread reader = startOutputReader(process.getInputStream(), output, truncated);

            boolean finished = process.waitFor(timeout, TimeUnit.SECONDS);
            if (!finished) {
                destroyProcessTree(process);
            }
            reader.join(OUTPUT_DRAIN_MILLIS);
            long cost = System.currentTimeMillis() - start;

            CommandResponse response = new CommandResponse();
            response.setOutput(output.toString(StandardCharsets.UTF_8));
            response.setTruncated(truncated.get());
            response.setDurationMs(cost);
            String truncatedHint = truncated.get() ? "（输出超过 " + MAX_OUTPUT_BYTES + " 字节，已截断）" : "";
            if (!finished) {
                response.setSuccess(false);
                response.setMessage("执行超时(" + timeout + "s)，已终止进程" + truncatedHint);
                log.info("❌ 调用工具 {executeCommand} 超时 command: {} cost: {}ms", commandLine, cost);
                return response;
            }
            int exitCode = process.exitValue();
            response.setExitCode(exitCode);
            response.setSuccess(exitCode == 0);
            response.setMessage("执行完成，退出码 " + exitCode + truncatedHint);
            log.info("✅ 成功调用工具 {executeCommand} command: {} exitCode: {} cost: {}ms", commandLine, exitCode, cost);
            return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            destroyProcessTree(process);
            log.info("❌ 调用工具 {executeCommand} 被中断 command: {}", commandLine);
            return CommandResponse.fail("执行被中断");
        } catch (Exception e) {
            destroyProcessTree(process);
            log.info("❌ 调用工具 {executeCommand} 失败: {} command: {}", e.getMessage(), commandLine);
            return CommandResponse.fail("执行失败: " + e.getMessage());
        }
    }

    /**
     * 校验命令与参数，返回解析后的可执行文件绝对路径
     */
    private Path checkCommand(String command, List<String> args, Path rootDir, Path workDir) throws IOException {
        if (command == null || command.isBlank()) {
            throw new IllegalArgumentException("命令不能为空");
        }
        // 只允许命令名，禁止路径形式，防止执行工作目录中自行写入的脚本绕过黑名单
        if (command.contains("/") || command.contains("\\")) {
            throw new IllegalArgumentException("command 只能是命令名，不能包含路径: " + command);
        }
        String name = command.toLowerCase(Locale.ROOT);
        checkBlocked(name, command);

        Path executable = resolveExecutable(command, rootDir);
        // 软链接别名（如 python -> python3.14）按真实文件名再校验一次
        String realName = executable.toRealPath().getFileName().toString().toLowerCase(Locale.ROOT);
        checkBlocked(realName, command);

        Set<String> blockedArgs = BLOCKED_ARGS.getOrDefault(name, Set.of());
        for (String arg : args) {
            if (arg == null) {
                throw new IllegalArgumentException("参数不能为 null");
            }
            for (String blocked : blockedArgs) {
                if (arg.equals(blocked) || arg.startsWith(blocked + "=")) {
                    throw new IllegalArgumentException("危险参数已被禁止: " + arg);
                }
            }
            checkPathArgument(rootDir, workDir, arg);
        }
        return executable;
    }

    private void checkBlocked(String name, String command) {
        if (BLOCKED_COMMANDS.contains(name) || BLOCKED_COMMAND_PREFIXES.stream().anyMatch(name::startsWith)) {
            throw new IllegalArgumentException("危险命令已被禁止: " + command);
        }
    }

    /**
     * 在安全的 PATH 中查找可执行文件；不依赖 JVM 的查找逻辑，避免父进程 PATH 中的相对路径或工作目录被利用
     */
    private Path resolveExecutable(String command, Path rootDir) {
        for (String dir : safePath(rootDir).split(File.pathSeparator)) {
            Path candidate = Paths.get(dir, command);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("命令不存在: " + command);
    }

    /**
     * 路径类参数必须落在工作目录内：绝对路径、含 .. 的路径、已存在的路径（含软链接）都要校验
     */
    private void checkPathArgument(Path rootDir, Path workDir, String arg) throws IOException {
        // 选项形式 --file=/etc/passwd 取等号后的值检查
        String value = arg.startsWith("-") && arg.contains("=") ? arg.substring(arg.indexOf('=') + 1) : arg;
        if (value.isEmpty()) {
            return;
        }
        Path candidate;
        try {
            candidate = workDir.resolve(value).normalize();
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("非法参数: " + arg);
        }
        boolean pathLike = value.startsWith("/") || value.contains("..")
                || Files.exists(candidate, LinkOption.NOFOLLOW_LINKS);
        if (!pathLike) {
            return;
        }
        if (!candidate.startsWith(rootDir)) {
            throw new IllegalArgumentException("路径超出工作目录范围: " + arg);
        }
        if (Files.exists(candidate) && !candidate.toRealPath().startsWith(rootDir.toRealPath())) {
            throw new IllegalArgumentException("路径超出工作目录范围: " + arg);
        }
    }

    private Path resolveWorkDir(Path rootDir, String workDir) throws IOException {
        Path target = (workDir == null || workDir.isBlank()) ? rootDir : rootDir.resolve(workDir).normalize();
        if (!target.startsWith(rootDir)) {
            throw new IllegalArgumentException("工作目录超出范围: " + workDir);
        }
        if (!Files.isDirectory(target)) {
            throw new IllegalArgumentException("工作目录不存在: " + workDir);
        }
        if (!target.toRealPath().startsWith(rootDir.toRealPath())) {
            throw new IllegalArgumentException("工作目录超出范围: " + workDir);
        }
        return target;
    }

    private int timeoutOf(Integer timeoutSeconds) {
        if (timeoutSeconds == null || timeoutSeconds <= 0) {
            return DEFAULT_TIMEOUT_SECONDS;
        }
        return Math.min(timeoutSeconds, MAX_TIMEOUT_SECONDS);
    }

    /**
     * 只保留绝对路径且不在工作目录内的 PATH 条目
     */
    private String safePath(Path rootDir) {
        String path = Arrays.stream(Objects.toString(System.getenv("PATH"), "").split(File.pathSeparator))
                .filter(entry -> !entry.isBlank())
                .filter(entry -> {
                    try {
                        Path dir = Paths.get(entry);
                        return dir.isAbsolute() && !dir.normalize().startsWith(rootDir);
                    } catch (InvalidPathException e) {
                        return false;
                    }
                })
                .collect(Collectors.joining(File.pathSeparator));
        return path.isEmpty() ? DEFAULT_PATH : path;
    }

    /**
     * 清空继承的环境变量，避免 API Key 等敏感信息泄露给子进程；HOME 指向工作目录，隔离用户目录下的配置和密钥
     */
    private void sanitizeEnvironment(Map<String, String> environment, Path rootDir) {
        String lang = environment.getOrDefault("LANG", "en_US.UTF-8");
        environment.clear();
        environment.put("PATH", safePath(rootDir));
        environment.put("HOME", rootDir.toString());
        environment.put("LANG", lang);
    }

    /**
     * 并发读取输出，否则管道缓冲区写满后子进程会阻塞；超出上限的部分继续读取但丢弃
     */
    private Thread startOutputReader(InputStream inputStream, ByteArrayOutputStream output, AtomicBoolean truncated) {
        Thread reader = new Thread(() -> {
            byte[] buffer = new byte[8192];
            try (inputStream) {
                int read;
                while ((read = inputStream.read(buffer)) != -1) {
                    int remain = MAX_OUTPUT_BYTES - output.size();
                    if (remain > 0) {
                        output.write(buffer, 0, Math.min(read, remain));
                    }
                    if (read > remain) {
                        truncated.set(true);
                    }
                }
            } catch (IOException ignored) {
                // 进程被终止时管道关闭，忽略
            }
        }, "terminal-tool-output");
        reader.setDaemon(true);
        reader.start();
        return reader;
    }

    /**
     * 先终止子孙进程再终止自身，避免超时后残留后台进程
     */
    private void destroyProcessTree(Process process) {
        if (process == null || !process.isAlive()) {
            return;
        }
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class CommandRequest {
        @JsonProperty(required = true, value = "command")
        @JsonPropertyDescription("命令名，不能包含路径和参数，如 ls、git、grep")
        private String command;

        @JsonProperty(value = "args")
        @JsonPropertyDescription("命令参数列表，每个参数一项，如 [\"-la\", \"notes\"]；不支持shell语法")
        private List<String> args;

        @JsonProperty(value = "workDir")
        @JsonPropertyDescription("执行目录，相对工作根目录的路径；为空表示工作根目录")
        private String workDir;

        @JsonProperty(value = "timeoutSeconds")
        @JsonPropertyDescription("超时时间，秒，默认30，最大120")
        private Integer timeoutSeconds;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class CommandResponse {
        @JsonProperty(required = true, value = "success")
        @JsonPropertyDescription("是否执行成功，退出码为0时为true")
        private Boolean success;

        @JsonProperty(required = true, value = "message")
        @JsonPropertyDescription("执行结果说明或失败原因")
        private String message;

        @JsonProperty(value = "exitCode")
        @JsonPropertyDescription("进程退出码；超时或未执行时为空")
        private Integer exitCode;

        @JsonProperty(value = "output")
        @JsonPropertyDescription("命令输出，stdout与stderr合并")
        private String output;

        @JsonProperty(value = "truncated")
        @JsonPropertyDescription("输出是否被截断")
        private Boolean truncated;

        @JsonProperty(value = "durationMs")
        @JsonPropertyDescription("执行耗时，毫秒")
        private Long durationMs;

        public static CommandResponse fail(String message) {
            CommandResponse response = new CommandResponse();
            response.setSuccess(false);
            response.setMessage(message);
            return response;
        }
    }

}
