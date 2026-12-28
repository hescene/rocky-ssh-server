package cn.syo.domain.common;

import cn.syo.types.exception.AppException;
import cn.syo.types.exception.ExceptionCause;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * 模型服务地址访问策略（防 SSRF、禁止非 http/https、禁止重定向及云元数据访问）。
 * 默认禁止回环、私网、链路本地、CGNAT 与云元数据地址；
 * 自部署场景可通过配置 app.model-url.allow-private-addresses=true 或 app.model-url.allowed-hosts 显式放行。
 */
@Component
public class ModelUrlPolicy {

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    /** 在 OkHttp Dns 回调中携带策略拒绝原因，便于上层精准还原 AppException（不降级为普通列表拉取失败） */
    public static final class DisallowedHostException extends UnknownHostException {
        private final AppException policyException;

        public DisallowedHostException(AppException policyException) {
            super(policyException.getInfo());
            this.policyException = policyException;
        }

        public AppException policyException() {
            return policyException;
        }
    }

    private static final Set<String> ALWAYS_BLOCKED_METADATA_HOSTS = Set.of(
            "metadata.google.internal",
            "metadata.goog",
            "instance-data",
            "instance-data.ec2.internal"
    );

    private static final Set<String> PRIVATE_HOST_EXACT = Set.of(
            "localhost",
            "localhost.localdomain",
            "ip6-localhost",
            "ip6-loopback"
    );

    private static final ModelUrlPolicy STRICT_DEFAULT = new ModelUrlPolicy(false, Set.of(), false, false, InetAddress::getAllByName);

    private final boolean allowPrivateAddresses;
    private final Set<String> allowedHosts;
    private final boolean allowSystemProxy;
    private final boolean allowFakeIp;
    private final DnsResolver dnsResolver;

    @Autowired
    public ModelUrlPolicy(
            @Value("${app.model-url.allow-private-addresses:false}") boolean allowPrivateAddresses,
            @Value("${app.model-url.allowed-hosts:}") String allowedHostsCsv,
            @Value("${app.model-url.allow-system-proxy:false}") boolean allowSystemProxy,
            @Value("${app.model-url.allow-fake-ip:#{null}}") Boolean allowFakeIp,
            Environment environment) {
        this(
                allowPrivateAddresses,
                parseAllowedHosts(allowedHostsCsv),
                allowSystemProxy,
                resolveAllowFakeIp(allowFakeIp, environment),
                InetAddress::getAllByName);
    }

    public ModelUrlPolicy(boolean allowPrivateAddresses, Set<String> allowedHosts, DnsResolver dnsResolver) {
        this(allowPrivateAddresses, allowedHosts, false, false, dnsResolver);
    }

    public ModelUrlPolicy(boolean allowPrivateAddresses, Set<String> allowedHosts, boolean allowSystemProxy, DnsResolver dnsResolver) {
        this(allowPrivateAddresses, allowedHosts, allowSystemProxy, false, dnsResolver);
    }

    public ModelUrlPolicy(
            boolean allowPrivateAddresses,
            Set<String> allowedHosts,
            boolean allowSystemProxy,
            boolean allowFakeIp,
            DnsResolver dnsResolver) {
        this.allowPrivateAddresses = allowPrivateAddresses;
        this.allowedHosts = normalizeAllowedHosts(allowedHosts);
        this.allowSystemProxy = allowSystemProxy;
        this.allowFakeIp = allowFakeIp;
        this.dnsResolver = Objects.requireNonNull(dnsResolver, "dnsResolver 不能为 null");
    }

    public static ModelUrlPolicy strict() {
        return STRICT_DEFAULT;
    }

    public static ModelUrlPolicy strict(DnsResolver dnsResolver) {
        return new ModelUrlPolicy(false, Set.of(), false, false, dnsResolver);
    }

    public static ModelUrlPolicy allowingPrivateAddresses() {
        return new ModelUrlPolicy(true, Set.of(), false, true, InetAddress::getAllByName);
    }

    /** 供服务端静态配置模型使用：允许内网地址、代理 Fake-IP 与系统代理，但仍由 HTTP 客户端禁止 3xx 重定向与云元数据访问 */
    public static ModelUrlPolicy forStaticOperatorConfig() {
        return new ModelUrlPolicy(true, Set.of(), true, true, InetAddress::getAllByName);
    }

    public boolean isAllowPrivateAddresses() {
        return allowPrivateAddresses;
    }

    public boolean isAllowSystemProxy() {
        return allowSystemProxy;
    }

    public boolean isAllowFakeIp() {
        return allowFakeIp;
    }

    static boolean resolveAllowFakeIp(Boolean configured, Environment environment) {
        if (configured != null) {
            return configured;
        }
        if (environment == null) {
            return false;
        }
        for (String profile : environment.getActiveProfiles()) {
            if ("dev".equalsIgnoreCase(profile)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 校验并规范化模型 baseUrl（保存配置、拉取模型列表与动态装配共用）。
     */
    public String validateAndNormalize(String rawBaseUrl) {
        if (rawBaseUrl == null || rawBaseUrl.isBlank()) {
            throw rejected("模型服务地址不能为空");
        }
        String candidate = rawBaseUrl.trim();
        if (hasWhitespace(candidate)) {
            throw rejected("模型服务地址不能包含空白字符");
        }
        if (candidate.contains("://")) {
            String lower = candidate.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                throw rejected("模型服务地址仅支持 http 或 https 协议");
            }
        } else if (candidate.contains(":") && !looksLikeHostPort(candidate)) {
            throw rejected("模型服务地址仅支持 http 或 https 协议");
        } else {
            candidate = "https://" + candidate;
        }

        URI uri = parseAndValidateUri(candidate, false);
        validateResolvedHost(uri.getHost());

        String normalized = uri.toASCIIString();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    /**
     * 校验实际出站请求 URL（允许附带查询参数，但仍禁止非 http/https、userinfo、fragment 与非法目标地址）。
     */
    public void validateRequestUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw rejected("请求地址不能为空");
        }
        URI uri = parseAndValidateUri(rawUrl.trim(), true);
        validateResolvedHost(uri.getHost());
    }

    /**
     * 校验可选的相对接口路径（completionsPath / embeddingsPath），防止通过绝对地址或片段篡改目标主机。
     */
    public String validateRelativePath(String rawPath, String fieldName) {
        if (rawPath == null || rawPath.isBlank()) {
            return rawPath;
        }
        String trimmed = rawPath.trim();
        if (hasWhitespace(trimmed)
                || trimmed.contains("://")
                || trimmed.startsWith("//")
                || trimmed.contains("@")
                || trimmed.contains("?")
                || trimmed.contains("#")
                || trimmed.contains("\\")
                || containsDotDotSegment(trimmed)) {
            throw rejected(fieldName + " 必须是合法的相对路径");
        }
        return trimmed;
    }

    /**
     * 供 OkHttp Dns 使用的连接期解析与校验，防止 DNS 重绑定绕过。
     */
    public List<InetAddress> resolveAndValidateForConnect(String host) throws UnknownHostException {
        try {
            return resolveAndValidate(host);
        } catch (AppException e) {
            throw new DisallowedHostException(e);
        }
    }

    /**
     * 解析主机并校验所有返回的 IP 地址均满足访问策略。
     */
    public List<InetAddress> resolveAndValidate(String rawHost) {
        String host = normalizeHost(rawHost);
        if (host.isEmpty()) {
            throw rejected("模型服务地址缺少合法主机名");
        }
        if (allowedHosts.contains(host)) {
            return resolveHost(host);
        }
        if (ALWAYS_BLOCKED_METADATA_HOSTS.contains(host)) {
            throw rejected("模型服务地址不允许访问云元数据服务");
        }
        if (!allowPrivateAddresses && isPrivateHostname(host)) {
            throw rejected("模型服务地址不允许访问本机或内网地址");
        }

        boolean literalHost = isIpLiteral(host);
        List<InetAddress> addresses = resolveHost(host);
        for (InetAddress address : addresses) {
            if (isAlwaysBlockedMetadataAddress(address)) {
                throw rejected("模型服务地址不允许访问云元数据服务");
            }
            if (!allowPrivateAddresses) {
                if (isFakeIpAddress(address)) {
                    // 开发环境常见 Clash/Mihomo/Surge TUN Fake-IP（198.18.0.0/15）：仅允许公网域名解析命中，禁止直接填写该网段 IP 字面量
                    if (allowFakeIp && !literalHost) {
                        continue;
                    }
                    if (!literalHost) {
                        throw rejected("模型服务地址解析为代理 Fake-IP 网段（198.18.0.0/15），当前策略不允许访问");
                    }
                    throw rejected("模型服务地址不允许访问本机或内网地址");
                }
                if (isDisallowedNonPublicAddress(address)) {
                    throw rejected("模型服务地址不允许访问本机或内网地址");
                }
            }
        }
        return addresses;
    }

    public static void rejectRedirect(int statusCode) {
        if (statusCode >= 300 && statusCode < 400) {
            throw rejected("模型服务地址禁止重定向，请填写最终地址");
        }
    }

    private URI parseAndValidateUri(String candidate, boolean allowQuery) {
        URI uri;
        try {
            uri = new URI(candidate);
        } catch (URISyntaxException e) {
            throw rejected("模型服务地址格式不合法");
        }
        String scheme = uri.getScheme();
        if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            throw rejected("模型服务地址仅支持 http 或 https 协议");
        }
        if (uri.getRawUserInfo() != null) {
            throw rejected("模型服务地址不允许包含用户名或密码");
        }
        if (uri.getRawFragment() != null) {
            throw rejected("模型服务地址不允许包含片段标识");
        }
        if (!allowQuery && uri.getRawQuery() != null) {
            throw rejected("模型服务地址不允许包含查询参数");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw rejected("模型服务地址缺少合法主机名");
        }
        int port = uri.getPort();
        if (port != -1 && (port < 1 || port > 65535)) {
            throw rejected("模型服务地址端口不合法");
        }
        return uri;
    }

    private void validateResolvedHost(String host) {
        resolveAndValidate(host);
    }

    private List<InetAddress> resolveHost(String host) {
        try {
            InetAddress[] resolved = dnsResolver.resolve(host);
            if (resolved == null || resolved.length == 0) {
                throw rejected("无法解析模型服务地址主机名");
            }
            return Arrays.asList(resolved);
        } catch (UnknownHostException e) {
            throw rejected("无法解析模型服务地址主机名");
        }
    }

    static boolean isAlwaysBlockedMetadataAddress(InetAddress address) {
        byte[] bytes = address.getAddress();
        byte[] ipv4 = extractIpv4Bytes(address, bytes);
        if (ipv4 != null) {
            int b0 = ipv4[0] & 0xFF;
            int b1 = ipv4[1] & 0xFF;
            int b2 = ipv4[2] & 0xFF;
            int b3 = ipv4[3] & 0xFF;
            // AWS/GCP/Azure/Alibaba link-local metadata 169.254.169.254 与阿里云内网元数据 100.100.100.200
            if (b0 == 169 && b1 == 254 && b2 == 169 && b3 == 254) {
                return true;
            }
            if (b0 == 100 && b1 == 100 && b2 == 100 && b3 == 200) {
                return true;
            }
            return false;
        }
        // AWS EC2 IPv6 IMDS: fd00:ec2::254
        if (bytes.length == 16) {
            return (bytes[0] & 0xFF) == 0xFD
                    && (bytes[1] & 0xFF) == 0x00
                    && (bytes[2] & 0xFF) == 0x0E
                    && (bytes[3] & 0xFF) == 0xC2
                    && bytes[4] == 0 && bytes[5] == 0 && bytes[6] == 0 && bytes[7] == 0
                    && bytes[8] == 0 && bytes[9] == 0 && bytes[10] == 0 && bytes[11] == 0
                    && bytes[12] == 0 && bytes[13] == 0
                    && (bytes[14] & 0xFF) == 0x02 && (bytes[15] & 0xFF) == 0x54;
        }
        return false;
    }

    static boolean isDisallowedNonPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        byte[] ipv4 = extractIpv4Bytes(address, bytes);
        if (ipv4 != null) {
            return isDisallowedIpv4(ipv4);
        }
        if (address instanceof Inet6Address && bytes.length == 16) {
            int first = bytes[0] & 0xFF;
            // Unique Local Address (fc00::/7)
            if ((first & 0xFE) == 0xFC) {
                return true;
            }
            // Documentation prefix 2001:db8::/32
            if (first == 0x20 && (bytes[1] & 0xFF) == 0x01
                    && (bytes[2] & 0xFF) == 0x0D && (bytes[3] & 0xFF) == 0xB8) {
                return true;
            }
            // Discard prefix 100::/64
            if (first == 0x01 && bytes[1] == 0 && bytes[2] == 0 && bytes[3] == 0
                    && bytes[4] == 0 && bytes[5] == 0 && bytes[6] == 0 && bytes[7] == 0) {
                return true;
            }
        }
        return false;
    }

    private static byte[] extractIpv4Bytes(InetAddress address, byte[] bytes) {
        if (address instanceof Inet4Address && bytes.length == 4) {
            return bytes;
        }
        if (bytes.length == 16) {
            // IPv4-mapped IPv6 ::ffff:0:0/96
            boolean mapped = true;
            for (int i = 0; i < 10; i++) {
                if (bytes[i] != 0) {
                    mapped = false;
                    break;
                }
            }
            if (mapped && (bytes[10] & 0xFF) == 0xFF && (bytes[11] & 0xFF) == 0xFF) {
                return new byte[]{bytes[12], bytes[13], bytes[14], bytes[15]};
            }
            // IPv4-compatible IPv6 ::/96 (excluding :: and ::1 already handled)
            boolean compat = true;
            for (int i = 0; i < 12; i++) {
                if (bytes[i] != 0) {
                    compat = false;
                    break;
                }
            }
            if (compat) {
                return new byte[]{bytes[12], bytes[13], bytes[14], bytes[15]};
            }
            // NAT64 well-known prefix 64:ff9b::/96
            if ((bytes[0] & 0xFF) == 0x00 && (bytes[1] & 0xFF) == 0x64
                    && (bytes[2] & 0xFF) == 0xFF && (bytes[3] & 0xFF) == 0x9B
                    && bytes[4] == 0 && bytes[5] == 0 && bytes[6] == 0 && bytes[7] == 0
                    && bytes[8] == 0 && bytes[9] == 0 && bytes[10] == 0 && bytes[11] == 0) {
                return new byte[]{bytes[12], bytes[13], bytes[14], bytes[15]};
            }
        }
        return null;
    }

    private static boolean isDisallowedIpv4(byte[] b) {
        int b0 = b[0] & 0xFF;
        int b1 = b[1] & 0xFF;
        int b2 = b[2] & 0xFF;
        if (b0 == 0) return true;                                  // 0.0.0.0/8
        if (b0 == 10) return true;                                 // 10.0.0.0/8
        if (b0 == 100 && b1 >= 64 && b1 <= 127) return true;       // 100.64.0.0/10 (CGNAT / 阿里云内网)
        if (b0 == 127) return true;                                // 127.0.0.0/8
        if (b0 == 169 && b1 == 254) return true;                   // 169.254.0.0/16
        if (b0 == 172 && b1 >= 16 && b1 <= 31) return true;        // 172.16.0.0/12
        if (b0 == 192 && b1 == 0 && b2 == 0) return true;          // 192.0.0.0/24
        if (b0 == 192 && b1 == 0 && b2 == 2) return true;          // 192.0.2.0/24
        if (b0 == 192 && b1 == 168) return true;                   // 192.168.0.0/16
        if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;      // 198.18.0.0/15
        if (b0 == 198 && b1 == 51 && b2 == 100) return true;       // 198.51.100.0/24
        if (b0 == 203 && b1 == 0 && b2 == 113) return true;        // 203.0.113.0/24
        if (b0 >= 224) return true;                                // 224.0.0.0/4 multicast & 240.0.0.0/4 reserved
        return false;
    }

    static boolean isFakeIpAddress(InetAddress address) {
        byte[] bytes = address.getAddress();
        byte[] ipv4 = extractIpv4Bytes(address, bytes);
        if (ipv4 == null) {
            return false;
        }
        int b0 = ipv4[0] & 0xFF;
        int b1 = ipv4[1] & 0xFF;
        return b0 == 198 && (b1 == 18 || b1 == 19);
    }

    static boolean isIpLiteral(String host) {
        if (host == null || host.isEmpty()) {
            return false;
        }
        if (host.contains(":")) {
            return true;
        }
        String[] parts = host.split("\\.", -1);
        if (parts.length == 0) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty()) {
                return false;
            }
            if (part.startsWith("0x") || part.startsWith("0X")) {
                if (part.length() <= 2) {
                    return false;
                }
                for (int i = 2; i < part.length(); i++) {
                    char c = part.charAt(i);
                    boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
                    if (!hex) {
                        return false;
                    }
                }
            } else {
                for (int i = 0; i < part.length(); i++) {
                    if (!Character.isDigit(part.charAt(i))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean isPrivateHostname(String host) {
        if (PRIVATE_HOST_EXACT.contains(host)) {
            return true;
        }
        return host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal")
                || host.endsWith(".lan")
                || host.endsWith(".home.arpa");
    }

    private static String normalizeHost(String rawHost) {
        if (rawHost == null) return "";
        String host = rawHost.trim().toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        return host;
    }

    private static Set<String> parseAllowedHosts(String csv) {
        if (csv == null || csv.isBlank()) {
            return Set.of();
        }
        Set<String> result = new HashSet<>();
        for (String part : csv.split(",")) {
            String host = normalizeHost(part);
            if (!host.isEmpty()) {
                result.add(host);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    private static Set<String> normalizeAllowedHosts(Set<String> hosts) {
        if (hosts == null || hosts.isEmpty()) {
            return Set.of();
        }
        Set<String> result = new HashSet<>();
        for (String part : hosts) {
            String host = normalizeHost(part);
            if (!host.isEmpty()) {
                result.add(host);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    private static boolean looksLikeHostPort(String value) {
        // 允许 example.com:8080/v1 或 [::1]:8080/v1，拒绝 file:/etc/passwd、javascript:alert(1) 等显式协议
        if (value.startsWith("[")) {
            return value.contains("]:");
        }
        int colon = value.indexOf(':');
        if (colon <= 0) {
            return false;
        }
        int slash = value.indexOf('/');
        if (slash >= 0 && slash < colon) {
            return false;
        }
        String afterColon = slash >= 0 ? value.substring(colon + 1, slash) : value.substring(colon + 1);
        return !afterColon.isEmpty() && afterColon.chars().allMatch(Character::isDigit);
    }

    private static boolean hasWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsDotDotSegment(String path) {
        for (String segment : path.split("/")) {
            if ("..".equals(segment)) {
                return true;
            }
        }
        return false;
    }

    private static AppException rejected(String detail) {
        return new AppException(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), detail);
    }
}
