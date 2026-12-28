package cn.syo.domain.common;

import cn.syo.types.exception.AppException;
import cn.syo.types.exception.ExceptionCause;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelUrlPolicyTest {

    private static ModelUrlPolicy strictWithDns(Map<String, String[]> records) {
        return new ModelUrlPolicy(false, Set.of(), host -> resolveFromMap(records, host));
    }

    private static InetAddress[] resolveFromMap(Map<String, String[]> records, String host) throws UnknownHostException {
        String[] ips = records.get(host);
        if (ips == null) {
            throw new UnknownHostException(host);
        }
        InetAddress[] result = new InetAddress[ips.length];
        for (int i = 0; i < ips.length; i++) {
            result[i] = InetAddress.getByName(ips[i]);
        }
        return result;
    }

    @Test
    void allowsPublicHttpAndHttpsUrlsAndNormalizesTrailingSlash() {
        ModelUrlPolicy policy = strictWithDns(Map.of(
                "api.deepseek.com", new String[]{"93.184.216.34"}
        ));

        assertEquals("https://api.deepseek.com/v1", policy.validateAndNormalize("https://api.deepseek.com/v1///"));
        assertEquals("https://api.deepseek.com", policy.validateAndNormalize("api.deepseek.com/"));
        assertEquals("http://api.deepseek.com:8080/v1", policy.validateAndNormalize("http://api.deepseek.com:8080/v1/"));
    }

    @Test
    void rejectsNonHttpSchemesUserInfoQueryAndFragment() {
        ModelUrlPolicy policy = strictWithDns(Map.of(
                "api.deepseek.com", new String[]{"93.184.216.34"}
        ));

        for (String bad : new String[]{
                "",
                "   ",
                "file:///etc/passwd",
                "ftp://api.deepseek.com/v1",
                "gopher://api.deepseek.com:70/1",
                "javascript:alert(1)",
                "https://user:pass@api.deepseek.com/v1",
                "https://api.deepseek.com/v1?foo=bar",
                "https://api.deepseek.com/v1#frag"
        }) {
            AppException ex = assertThrows(AppException.class, () -> policy.validateAndNormalize(bad), "expected reject: " + bad);
            assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), ex.getCode());
        }
    }

    @Test
    void strictPolicyBlocksLoopbackPrivateMetadataCgnatAndIpv6InternalAddresses() {
        ModelUrlPolicy policy = strictWithDns(Map.ofEntries(
                Map.entry("127.0.0.1", new String[]{"127.0.0.1"}),
                Map.entry("0.0.0.0", new String[]{"0.0.0.0"}),
                Map.entry("10.0.0.8", new String[]{"10.0.0.8"}),
                Map.entry("172.16.1.2", new String[]{"172.16.1.2"}),
                Map.entry("192.168.1.5", new String[]{"192.168.1.5"}),
                Map.entry("169.254.169.254", new String[]{"169.254.169.254"}),
                Map.entry("100.64.0.1", new String[]{"100.64.0.1"}),
                Map.entry("100.100.100.200", new String[]{"100.100.100.200"}),
                Map.entry("::1", new String[]{"::1"}),
                Map.entry("fc00::1", new String[]{"fc00::1"}),
                Map.entry("fe80::1", new String[]{"fe80::1"}),
                Map.entry("mixed.example.com", new String[]{"93.184.216.34", "10.0.0.2"}),
                Map.entry("mapped.example.com", new String[]{"::ffff:127.0.0.1"})
        ));

        for (String url : new String[]{
                "http://localhost:11434",
                "http://sub.localhost:8080",
                "http://metadata.google.internal/computeMetadata/v1",
                "http://127.0.0.1:8080",
                "http://0.0.0.0:8080",
                "http://10.0.0.8:8000",
                "http://172.16.1.2:8000",
                "http://192.168.1.5:11434",
                "http://169.254.169.254/latest/meta-data",
                "http://100.64.0.1:8080",
                "http://100.100.100.200/latest/meta-data",
                "http://[::1]:11434",
                "http://[fc00::1]:8080",
                "http://[fe80::1]:8080",
                "https://mixed.example.com/v1",
                "https://mapped.example.com/v1"
        }) {
            AppException ex = assertThrows(AppException.class, () -> policy.validateAndNormalize(url), "expected reject: " + url);
            assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), ex.getCode());
        }
    }

    @Test
    void optInPrivatePolicyAllowsLocalAndLanWhileStillBlockingCloudMetadataUnlessExplicitlyAllowlisted() {
        ModelUrlPolicy.DnsResolver dns = host -> resolveFromMap(Map.of(
                "127.0.0.1", new String[]{"127.0.0.1"},
                "192.168.1.10", new String[]{"192.168.1.10"},
                "169.254.169.254", new String[]{"169.254.169.254"},
                "100.100.100.200", new String[]{"100.100.100.200"},
                "ollama.local", new String[]{"192.168.1.10"}
        ), host);

        ModelUrlPolicy allowPrivate = new ModelUrlPolicy(true, Set.of(), dns);
        assertEquals("http://127.0.0.1:11434", allowPrivate.validateAndNormalize("http://127.0.0.1:11434/"));
        assertEquals("http://192.168.1.10:8000/v1", allowPrivate.validateAndNormalize("http://192.168.1.10:8000/v1"));
        assertEquals("http://ollama.local:11434", allowPrivate.validateAndNormalize("http://ollama.local:11434"));

        assertThrows(AppException.class, () -> allowPrivate.validateAndNormalize("http://169.254.169.254/latest"));
        assertThrows(AppException.class, () -> allowPrivate.validateAndNormalize("http://100.100.100.200/latest"));
        assertThrows(AppException.class, () -> allowPrivate.validateAndNormalize("http://metadata.google.internal"));

        ModelUrlPolicy allowListedHost = new ModelUrlPolicy(false, Set.of("ollama.local"), dns);
        assertEquals("http://ollama.local:11434", allowListedHost.validateAndNormalize("http://ollama.local:11434"));
        assertThrows(AppException.class, () -> allowListedHost.validateAndNormalize("http://192.168.1.10:8000"));
    }

    @Test
    void validatesRelativePathsAndRejectsAuthorityOrTraversal() {
        ModelUrlPolicy policy = ModelUrlPolicy.strict();
        assertEquals("/v1/chat/completions", policy.validateRelativePath(" /v1/chat/completions ", "completionsPath"));
        assertEquals("", policy.validateRelativePath("", "completionsPath"));

        for (String bad : new String[]{
                "https://evil.com/chat",
                "//evil.com/chat",
                "/v1/../secret",
                "/v1/chat?x=1",
                "/v1/chat#frag",
                "/v1@evil.com/chat"
        }) {
            assertThrows(AppException.class, () -> policy.validateRelativePath(bad, "completionsPath"), "expected reject: " + bad);
        }
    }

    @Test
    void fakeIpDomainResolutionAllowedOnlyWhenEnabledWhileStillBlockingIpLiteralsAndLocalPrivate() {
        ModelUrlPolicy.DnsResolver dns = host -> resolveFromMap(Map.of(
                "api.deepseek.com", new String[]{"198.18.0.22"},
                "198.18.0.22", new String[]{"198.18.0.22"},
                "127.0.0.1", new String[]{"127.0.0.1"},
                "mixed-fake.example.com", new String[]{"198.18.0.22", "127.0.0.1"}
        ), host);

        // 1. 严格/生产模式默认拒绝 Fake-IP（并给出明确提示）
        ModelUrlPolicy strict = new ModelUrlPolicy(false, Set.of(), false, false, dns);
        AppException strictEx = assertThrows(AppException.class,
                () -> strict.validateAndNormalize("https://api.deepseek.com/v1"));
        assertEquals(ExceptionCause.MODEL_URL_NOT_ALLOWED.code(), strictEx.getCode());
        assertTrue(strictEx.getInfo().contains("198.18.0.0/15"));

        // 2. 开启 allowFakeIp（dev 默认）：允许公网域名解析命中 198.18.0.0/15，但仍拒绝直接填 IP 字面量、localhost 与混杂私网 IP
        ModelUrlPolicy devLike = new ModelUrlPolicy(false, Set.of(), false, true, dns);
        assertEquals("https://api.deepseek.com/v1", devLike.validateAndNormalize("https://api.deepseek.com/v1/"));
        assertThrows(AppException.class, () -> devLike.validateAndNormalize("http://198.18.0.22/v1"));
        assertThrows(AppException.class, () -> devLike.validateAndNormalize("http://localhost:8080/v1"));
        assertThrows(AppException.class, () -> devLike.validateAndNormalize("http://127.0.0.1:8080/v1"));
        assertThrows(AppException.class, () -> devLike.validateAndNormalize("https://mixed-fake.example.com/v1"));

        // 3. Profile 推导：dev 默认放行 Fake-IP，prod 默认关闭，显式配置优先
        StandardEnvironment devEnv = new StandardEnvironment();
        devEnv.setActiveProfiles("dev");
        assertTrue(ModelUrlPolicy.resolveAllowFakeIp(null, devEnv));
        assertFalse(ModelUrlPolicy.resolveAllowFakeIp(false, devEnv));

        StandardEnvironment prodEnv = new StandardEnvironment();
        prodEnv.setActiveProfiles("prod");
        assertFalse(ModelUrlPolicy.resolveAllowFakeIp(null, prodEnv));
        assertTrue(ModelUrlPolicy.resolveAllowFakeIp(true, prodEnv));
    }
}
