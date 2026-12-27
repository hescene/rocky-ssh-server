package cn.syo.infrastructure.persistent.repository;

import cn.syo.domain.agent.repository.SessionSnapshotStore;
import cn.syo.domain.agent.repository.SessionSnapshotStore.Meta;
import cn.syo.infrastructure.persistent.dao.IAgentSessionSnapshotDao;
import cn.syo.infrastructure.persistent.po.AgentSessionSnapshot;
import cn.syo.infrastructure.persistent.redis.IRedisService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author syo
 * @description SessionSnapshotStoreRepository 最小单测（24.Agent会话历史持久化）。
 * 纯内存 fake 模拟 MySQL 的 CAS/唯一键/软删除语义与 Redisson 缓存，不连接数据库/Redis。
 * @date 2026-12-27 12:00
 */
class SessionSnapshotStoreRepositoryTest {

    @Test
    void 新建save版本0到1并可按版本load() {
        FakeDao dao = new FakeDao();
        SessionSnapshotStore store = store(dao, fakeRedis(new HashMap<>()));
        Meta v0 = new Meta("app", "client:1", "s1", 0);
        store.save(v0, "p1");
        List<Meta> list = store.list("client:1");
        assertEquals(1, list.size());
        assertEquals(1, list.get(0).version());
        assertEquals("p1", store.load(new Meta("app", "client:1", "s1", 1)).orElseThrow());
        assertTrue(store.load(v0).isEmpty(), "load(v0) 应为空");
    }

    @Test
    void 连续save版本递增且旧版本load为空() {
        FakeDao dao = new FakeDao();
        SessionSnapshotStore store = store(dao, fakeRedis(new HashMap<>()));
        store.save(new Meta("app", "c", "s", 0), "p1");
        store.save(new Meta("app", "c", "s", 1), "p2");
        assertEquals("p2", store.load(new Meta("app", "c", "s", 2)).orElseThrow());
        assertTrue(store.load(new Meta("app", "c", "s", 1)).isEmpty(), "旧版本 load 应为空");
        assertEquals(2, store.list("c").get(0).version());
    }

    @Test
    void 过期版本save抛乐观锁异常() {
        FakeDao dao = new FakeDao();
        SessionSnapshotStore store = store(dao, fakeRedis(new HashMap<>()));
        store.save(new Meta("app", "c", "s", 0), "p1");
        assertThrows(OptimisticLockingFailureException.class,
                () -> store.save(new Meta("app", "c", "s", 0), "p2"), "重复版本0 save 应冲突");
        assertThrows(OptimisticLockingFailureException.class,
                () -> store.save(new Meta("app", "c", "s", 9), "p2"), "错误版本 save 应冲突");
        assertEquals("p1", store.load(new Meta("app", "c", "s", 1)).orElseThrow(), "冲突后内容不应变化");
    }

    @Test
    void delete后不可复活且重复delete返回false() {
        FakeDao dao = new FakeDao();
        SessionSnapshotStore store = store(dao, fakeRedis(new HashMap<>()));
        store.save(new Meta("app", "c", "s", 0), "p1");
        assertTrue(store.delete(new Meta("app", "c", "s", 1)), "delete(v1) 应成功");
        assertTrue(store.load(new Meta("app", "c", "s", 1)).isEmpty(), "删除后 load 应为空");
        assertTrue(store.list("c").isEmpty(), "删除后 list 应为空");
        assertThrows(OptimisticLockingFailureException.class,
                () -> store.save(new Meta("app", "c", "s", 1), "p2"), "已删会话按墓碑版本 save 应冲突");
        assertThrows(OptimisticLockingFailureException.class,
                () -> store.save(new Meta("app", "c", "s", 0), "p2"), "已删会话按版本0 save 应冲突（禁止复活）");
        assertFalse(store.delete(new Meta("app", "c", "s", 1)), "重复 delete 应返回 false");
        assertFalse(store.delete(new Meta("app", "c", "s", 2)), "墓碑版本 delete 应返回 false");
    }

    @Test
    void appId与clientId与sessionId大小写严格隔离() {
        FakeDao dao = new FakeDao();
        SessionSnapshotStore store = store(dao, fakeRedis(new HashMap<>()));
        store.save(new Meta("App", "Client:1", "S1", 0), "upper");
        store.save(new Meta("app", "client:1", "s1", 0), "lower");
        assertEquals(1, store.list("Client:1").size(), "大小写 clientId 应各自隔离");
        assertEquals(1, store.list("client:1").size(), "大小写 clientId 应各自隔离");
        assertEquals("upper", store.load(new Meta("App", "Client:1", "S1", 1)).orElseThrow());
        assertEquals("lower", store.load(new Meta("app", "client:1", "s1", 1)).orElseThrow());
        assertTrue(store.load(new Meta("app", "Client:1", "S1", 1)).isEmpty(), "混合大小写不应命中");
    }

    @Test
    void 缓存只存版本化payload带TTL且命中不走DB() {
        FakeDao dao = new FakeDao();
        Map<String, String> cache = new HashMap<>();
        FakeRedis redis = new FakeRedis();
        SessionSnapshotStore store = store(dao, fakeRedis(cache, redis));
        store.save(new Meta("app", "c", "s", 0), "p1");
        String v1Key = SessionSnapshotStoreRepository.CACHE_KEY_PREFIX + "app:c:s:v1";
        assertEquals("p1", cache.get(v1Key), "save 后缓存应写入版本化 payload");
        assertEquals(SessionSnapshotStoreRepository.CACHE_TTL_MILLIS, redis.lastTtl, "缓存写入应带 TTL");
        int before = dao.queryPayloadCalls;
        assertEquals("p1", store.load(new Meta("app", "c", "s", 1)).orElseThrow(), "缓存命中应返回 p1");
        assertEquals(before, dao.queryPayloadCalls, "缓存命中不应查 DB");
        store.save(new Meta("app", "c", "s", 1), "p2");
        assertFalse(cache.containsKey(v1Key), "save 后旧版本缓存应失效");
        assertEquals("p2", cache.get(SessionSnapshotStoreRepository.CACHE_KEY_PREFIX + "app:c:s:v2"), "新版本缓存应写入");
    }

    @Test
    void 缓存故障降级不影响读写删() {
        FakeDao dao = new FakeDao();
        IRedisService broken = (IRedisService) Proxy.newProxyInstance(
                IRedisService.class.getClassLoader(), new Class<?>[]{IRedisService.class},
                (p, m, a) -> {
                    throw new RuntimeException("redis down");
                });
        SessionSnapshotStore store = store(dao, broken);
        store.save(new Meta("app", "c", "s", 0), "p1");
        assertEquals("p1", store.load(new Meta("app", "c", "s", 1)).orElseThrow(), "缓存故障时 load 应降级读 DB");
        store.save(new Meta("app", "c", "s", 1), "p2");
        assertTrue(store.delete(new Meta("app", "c", "s", 2)), "缓存故障时 delete 应正常");
        assertTrue(store.list("c").isEmpty(), "删除后 list 应为空");
    }

    @Test
    void 无Redis实例时正常工作() {
        FakeDao dao = new FakeDao();
        SessionSnapshotStore store = store(dao, null);
        store.save(new Meta("app", "c", "s", 0), "p1");
        assertEquals("p1", store.load(new Meta("app", "c", "s", 1)).orElseThrow(), "无 Redis 时 load 应正常");
        assertTrue(store.delete(new Meta("app", "c", "s", 1)), "无 Redis 时 delete 应正常");
    }

    @Test
    void 并发新建唯一键冲突转乐观锁异常() {
        FakeDao dao = new FakeDao();
        SessionSnapshotStore store = store(dao, fakeRedis(new HashMap<>()));
        store.save(new Meta("app", "c", "s", 0), "p1");
        // 模拟竞态：countByKey 误报不存在，插入时唯一键兜底
        FakeDao racing = new FakeDao() {
            @Override
            public int countByKey(String appId, String clientId, String sessionId) {
                return 0;
            }
        };
        racing.rows.putAll(dao.rows);
        SessionSnapshotStore racingStore = store(racing, fakeRedis(new HashMap<>()));
        assertThrows(OptimisticLockingFailureException.class,
                () -> racingStore.save(new Meta("app", "c", "s", 0), "p2"), "并发新建应转乐观锁冲突");
    }

    @Test
    void 非法参数校验() {
        FakeDao dao = new FakeDao();
        SessionSnapshotStore store = store(dao, fakeRedis(new HashMap<>()));
        assertThrows(NullPointerException.class,
                () -> store.save(new Meta("app", "c", "s", 0), null), "null payload 应拒绝");
        assertThrows(IllegalArgumentException.class,
                () -> store.save(new Meta("app", "c", "s", -1), "p"), "负版本应拒绝");
        assertThrows(IllegalArgumentException.class, () -> store.list(" "), "空 clientId 应拒绝");
    }

    // ---------- 工具 ----------

    private static SessionSnapshotStore store(IAgentSessionSnapshotDao dao, IRedisService redis) {
        SessionSnapshotStoreRepository repo = new SessionSnapshotStoreRepository();
        set(repo, "snapshotDao", dao);
        set(repo, "redisService", redis);
        return repo;
    }

    private static void set(Object target, String field, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(field);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static IRedisService fakeRedis(Map<String, String> cache) {
        return fakeRedis(cache, new FakeRedis());
    }

    private static IRedisService fakeRedis(Map<String, String> cache, FakeRedis fake) {
        fake.proxy = (IRedisService) Proxy.newProxyInstance(
                IRedisService.class.getClassLoader(), new Class<?>[]{IRedisService.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getValue" -> cache.get((String) a[0]);
                    case "setValue" -> {
                        if (a.length == 3) {
                            fake.lastTtl = (Long) a[2];
                        }
                        cache.put((String) a[0], (String) a[1]);
                        yield null;
                    }
                    case "remove" -> {
                        cache.remove((String) a[0]);
                        yield null;
                    }
                    case "isExists" -> cache.containsKey((String) a[0]);
                    default -> throw new UnsupportedOperationException(m.getName());
                });
        return fake.proxy;
    }

    private static class FakeRedis {
        IRedisService proxy;
        long lastTtl = -1;
    }

    /**
     * 内存 fake：以大小写敏感的三元组为键，模拟 MySQL 的 CAS/唯一键/软删除语义
     */
    private static class FakeDao implements IAgentSessionSnapshotDao {

        static class Row {
            long version;
            String payload;
            boolean deleted;
        }

        final Map<String, Row> rows = new HashMap<>();
        int queryPayloadCalls = 0;

        private String key(String appId, String clientId, String sessionId) {
            return appId + '\u0000' + clientId + '\u0000' + sessionId;
        }

        @Override
        public List<AgentSessionSnapshot> queryLiveByClientId(String clientId) {
            List<AgentSessionSnapshot> result = new ArrayList<>();
            rows.forEach((k, r) -> {
                String[] parts = k.split("\u0000", -1);
                if (parts[1].equals(clientId) && !r.deleted) {
                    result.add(AgentSessionSnapshot.builder()
                            .appId(parts[0]).clientId(parts[1]).sessionId(parts[2]).version(r.version)
                            .build());
                }
            });
            return result;
        }

        @Override
        public String queryPayload(String appId, String clientId, String sessionId, long version) {
            queryPayloadCalls++;
            Row r = rows.get(key(appId, clientId, sessionId));
            return r != null && !r.deleted && r.version == version ? r.payload : null;
        }

        @Override
        public int casUpdatePayload(String appId, String clientId, String sessionId, long expectedVersion, String payload) {
            Row r = rows.get(key(appId, clientId, sessionId));
            if (r == null || r.deleted || r.version != expectedVersion) {
                return 0;
            }
            r.payload = payload;
            r.version++;
            return 1;
        }

        @Override
        public int insertFirstSnapshot(String appId, String clientId, String sessionId, String payload) {
            String k = key(appId, clientId, sessionId);
            if (rows.containsKey(k)) {
                throw new DuplicateKeyException("uk_app_client_session");
            }
            Row r = new Row();
            r.version = 1;
            r.payload = payload;
            rows.put(k, r);
            return 1;
        }

        @Override
        public int casMarkDeleted(String appId, String clientId, String sessionId, long expectedVersion) {
            Row r = rows.get(key(appId, clientId, sessionId));
            if (r == null || r.deleted || r.version != expectedVersion) {
                return 0;
            }
            r.deleted = true;
            r.version++;
            return 1;
        }

        @Override
        public int countByKey(String appId, String clientId, String sessionId) {
            return rows.containsKey(key(appId, clientId, sessionId)) ? 1 : 0;
        }
    }
}
