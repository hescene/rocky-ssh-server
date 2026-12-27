package cn.syo.infrastructure.persistent.repository;

import cn.syo.domain.agent.repository.SessionSnapshotStore;
import cn.syo.infrastructure.persistent.dao.IAgentSessionSnapshotDao;
import cn.syo.infrastructure.persistent.po.AgentSessionSnapshot;
import cn.syo.infrastructure.persistent.redis.IRedisService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * @author syo
 * @description Agent会话历史快照仓储实现（24.Agent会话历史持久化）。
 * MySQL 为唯一事实来源：先写库，成功后再维护 Redisson 缓存；
 * 缓存只存"版本化 payload"（key 含版本，TTL 过期），任何缓存故障都降级为直读/直写数据库。
 * 日志与异常信息只含定位标识，不记录快照内容。
 * @date 2026-12-27 12:00
 */
@Slf4j
@Repository
public class SessionSnapshotStoreRepository implements SessionSnapshotStore {

    static final String CACHE_KEY_PREFIX = "rocky:agent:session:snapshot:";
    static final long CACHE_TTL_MILLIS = Duration.ofMinutes(30).toMillis();

    @Resource
    private IAgentSessionSnapshotDao snapshotDao;

    @Autowired(required = false)
    private IRedisService redisService;

    @Override
    public List<Meta> list(String clientId) {
        requireText(clientId, "clientId");
        return snapshotDao.queryLiveByClientId(clientId).stream()
                .map(po -> new Meta(po.getAppId(), po.getClientId(), po.getSessionId(), po.getVersion()))
                .toList();
    }

    @Override
    public Optional<String> load(Meta meta) {
        validate(meta);
        String key = cacheKey(meta);
        if (redisService != null) {
            try {
                String cached = redisService.getValue(key);
                if (cached != null) {
                    return Optional.of(cached);
                }
            } catch (Exception e) {
                log.warn("⚠️ 读取会话快照缓存失败，降级查询数据库: sessionId={}, {}", meta.sessionId(), e.getClass().getSimpleName());
            }
        }
        String payload = snapshotDao.queryPayload(meta.appId(), meta.clientId(), meta.sessionId(), meta.version());
        if (payload != null) {
            cachePut(key, payload, meta.sessionId());
        }
        return Optional.ofNullable(payload);
    }

    @Override
    public void save(Meta meta, String payload) {
        validate(meta);
        Objects.requireNonNull(payload, "payload 不能为 null");

        int updated = snapshotDao.casUpdatePayload(meta.appId(), meta.clientId(), meta.sessionId(), meta.version(), payload);
        if (updated == 0) {
            // 版本不匹配、已删除（禁止复活）、或从未存在且预期版本非0，均为乐观锁冲突
            if (meta.version() != 0 || snapshotDao.countByKey(meta.appId(), meta.clientId(), meta.sessionId()) > 0) {
                throw conflict(meta);
            }
            try {
                snapshotDao.insertFirstSnapshot(meta.appId(), meta.clientId(), meta.sessionId(), payload);
            } catch (DuplicateKeyException e) {
                // 并发新建：唯一键兜底，后到者按乐观锁冲突处理
                throw conflict(meta);
            }
        }

        // DB 写入成功后再维护缓存：失效旧版本 key，写入新版本 key（缓存故障不影响持久化结果）
        long newVersion = meta.version() + 1;
        cacheRemove(cacheKey(meta), meta.sessionId());
        cachePut(cacheKey(new Meta(meta.appId(), meta.clientId(), meta.sessionId(), newVersion)), payload, meta.sessionId());
    }

    @Override
    public boolean delete(Meta meta) {
        validate(meta);
        boolean removed = snapshotDao.casMarkDeleted(meta.appId(), meta.clientId(), meta.sessionId(), meta.version()) == 1;
        if (removed) {
            cacheRemove(cacheKey(meta), meta.sessionId());
        }
        return removed;
    }

    private OptimisticLockingFailureException conflict(Meta meta) {
        return new OptimisticLockingFailureException(String.format(
                "会话快照乐观锁冲突: appId=%s, sessionId=%s, expectedVersion=%d",
                meta.appId(), meta.sessionId(), meta.version()));
    }

    /**
     * 版本化缓存 key：三元组逐段 URL 编码，避免分隔符碰撞导致隔离失效
     */
    private static String cacheKey(Meta meta) {
        return CACHE_KEY_PREFIX + encode(meta.appId()) + ":" + encode(meta.clientId()) + ":"
                + encode(meta.sessionId()) + ":v" + meta.version();
    }

    private static String encode(String part) {
        return URLEncoder.encode(part, StandardCharsets.UTF_8);
    }

    private void cachePut(String key, String payload, String sessionId) {
        if (redisService == null) {
            return;
        }
        try {
            redisService.setValue(key, payload, CACHE_TTL_MILLIS);
        } catch (Exception e) {
            log.warn("⚠️ 写入会话快照缓存失败，降级忽略: sessionId={}, {}", sessionId, e.getClass().getSimpleName());
        }
    }

    private void cacheRemove(String key, String sessionId) {
        if (redisService == null) {
            return;
        }
        try {
            redisService.remove(key);
        } catch (Exception e) {
            log.warn("⚠️ 失效会话快照缓存失败，降级忽略: sessionId={}, {}", sessionId, e.getClass().getSimpleName());
        }
    }

    private static void validate(Meta meta) {
        Objects.requireNonNull(meta, "meta 不能为 null");
        requireText(meta.appId(), "appId");
        requireText(meta.clientId(), "clientId");
        requireText(meta.sessionId(), "sessionId");
        if (meta.version() < 0) {
            throw new IllegalArgumentException("version 不能为负数");
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
    }
}
