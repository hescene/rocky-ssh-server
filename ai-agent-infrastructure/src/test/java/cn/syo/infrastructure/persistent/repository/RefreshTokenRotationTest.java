package cn.syo.infrastructure.persistent.repository;

import cn.syo.domain.user.model.entity.UserEntity;
import cn.syo.domain.user.model.vo.UserAuthProperties;
import cn.syo.domain.user.service.auth.IUserAuthService;
import cn.syo.domain.user.service.auth.impl.JwtTokenService;
import cn.syo.domain.user.service.auth.impl.UserAuthService;
import cn.syo.infrastructure.persistent.dao.IUserRefreshTokenDao;
import cn.syo.types.exception.AppException;
import cn.syo.types.exception.ExceptionCause;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RefreshTokenRotationTest {
    @EnableTransactionManagement
    @MapperScan(basePackageClasses = IUserRefreshTokenDao.class)
    static class TestConfig {}

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final String original = UUID.randomUUID().toString();
    private final AtomicInteger deviceUpdates = new AtomicInteger();
    private final AtomicBoolean failNextDeviceUpdate = new AtomicBoolean();
    private Runnable afterLookup = () -> {};
    private IUserAuthService auth;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() throws Exception {
        var db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        context.registerBean(EmbeddedDatabase.class, () -> db, bean -> bean.setDestroyMethodName("shutdown"));
        jdbc = new JdbcTemplate(db);
        jdbc.execute("""
                CREATE TABLE user_refresh_token (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL,
                    token_hash VARCHAR(64) NOT NULL UNIQUE, expires_at TIMESTAMP(6),
                    revoked SMALLINT DEFAULT 0, create_time TIMESTAMP, update_time TIMESTAMP
                )
                """);
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(db);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/UserRefreshTokenMapper.xml"));
        SqlSessionFactory sessions = factory.getObject();
        context.registerBean(SqlSessionFactory.class, () -> sessions);
        context.registerBean(DataSourceTransactionManager.class, () -> new DataSourceTransactionManager(db));
        context.registerBean(UserRepository.class, () -> new UserRepository() {
            @Override
            public UserEntity queryUserByUserId(Long userId) {
                afterLookup.run();
                return UserEntity.builder().userId(userId).username("test").status((short) 1).build();
            }

            @Override
            public void touchDevice(Long userId, String clientId) {
                if (failNextDeviceUpdate.getAndSet(false)) {
                    throw new AppException(ExceptionCause.AUTH_SERVICE_ERROR);
                }
                deviceUpdates.incrementAndGet();
            }
        });
        UserAuthProperties properties = new UserAuthProperties();
        properties.setJwtSecret(UUID.randomUUID().toString());
        context.registerBean(UserAuthProperties.class, () -> properties);
        context.register(TestConfig.class, UserAuthService.class, JwtTokenService.class);
        context.refresh();
        auth = context.getBean(IUserAuthService.class);
        context.getBean(IUserRefreshTokenDao.class)
                .saveRefreshToken(42L, DigestUtils.sha256Hex(original), LocalDateTime.now().plusHours(1));
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void onlyOneConcurrentRefreshCanIssueTokens() throws Exception {
        assertConcurrentRefresh(ExceptionCause.TOKEN_EXPIRES_ERROR.code());
    }

    @Test
    void competingRequestCanSucceedAfterFirstTransactionRollsBack() throws Exception {
        failNextDeviceUpdate.set(true);
        assertConcurrentRefresh(ExceptionCause.AUTH_SERVICE_ERROR.code());
    }

    private void assertConcurrentRefresh(String failureCode) throws Exception {
        // 强制两次请求都通过首次查询，再竞争同一条记录。
        CyclicBarrier bothRead = new CyclicBarrier(2);
        afterLookup = () -> {
            try {
                bothRead.await(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        };
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(this::refreshResult);
            var second = pool.submit(this::refreshResult);
            var results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(List.of(failureCode, "success"), results.stream().sorted().toList());
        } finally {
            pool.shutdownNow();
            afterLookup = () -> {};
        }
        assertEquals(1, deviceUpdates.get());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM user_refresh_token", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_refresh_token WHERE revoked = 0", Integer.class));
        assertEquals("203", refreshResult());
    }

    @Test
    void rejectsExpiryBetweenLookupAndConsumption() {
        afterLookup = () -> jdbc.update("UPDATE user_refresh_token SET expires_at = ?", LocalDateTime.now().minusSeconds(1));
        assertEquals("203", refreshResult());
        assertEquals(0, deviceUpdates.get());
    }

    @Test
    void failedIssuanceLeavesOriginalUsable() {
        var properties = context.getBean(UserAuthProperties.class);
        String secret = properties.getJwtSecret();
        properties.setJwtSecret(null);
        assertEquals("202", refreshResult());
        properties.setJwtSecret(secret);
        assertEquals("success", refreshResult());
    }

    @Test
    void failedReplacementInsertRollsBackConsumption() {
        // 只在本用例中禁止同一用户插入第二行，模拟新令牌落库失败。
        jdbc.execute("CREATE UNIQUE INDEX block_replacement ON user_refresh_token(user_id)");
        assertThrows(DuplicateKeyException.class, this::refreshResult);
        jdbc.execute("DROP INDEX block_replacement");
        assertEquals("success", refreshResult());
    }

    @Test
    void consumptionRequiresMatchingUserHashAndUnexpiredRecord() {
        var dao = context.getBean(IUserRefreshTokenDao.class);
        String hash = DigestUtils.sha256Hex(original);
        var expiry = dao.queryUserRefreshTokenByTokenHash(hash).getExpiresAt();
        var beforeExpiry = expiry.minusSeconds(1);
        assertEquals(0, dao.consumeRefreshToken(43L, hash, beforeExpiry));
        assertEquals(0, dao.consumeRefreshToken(42L, DigestUtils.sha256Hex("other"), beforeExpiry));
        assertEquals(0, dao.consumeRefreshToken(42L, hash, expiry));
        assertEquals(1, dao.consumeRefreshToken(42L, hash, beforeExpiry));
        assertEquals(0, dao.consumeRefreshToken(42L, hash, beforeExpiry));
    }

    @Test
    void logoutCommittedAfterLookupBlocksRefresh() {
        // 在另一个线程完成登出，避免复用刷新事务。
        afterLookup = () -> CompletableFuture.runAsync(() -> auth.logout(original))
                .orTimeout(5, TimeUnit.SECONDS).join();
        assertEquals("203", refreshResult());
        assertEquals(0, deviceUpdates.get());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_refresh_token", Integer.class));
    }

    @Test
    void logoutStillRevokesWithoutIssuingNewTokens() {
        auth.logout(original);
        assertEquals("203", refreshResult());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_refresh_token", Integer.class));
    }

    private String refreshResult() {
        try {
            var result = auth.refresh(original, "test-client");
            assertNotNull(result.getAccessToken());
            assertNotNull(result.getRefreshToken());
            return "success";
        } catch (AppException ex) {
            return ex.getCode();
        }
    }
}
