package cn.syo.infrastructure.persistent.repository;

import cn.syo.infrastructure.persistent.dao.IUserRefreshTokenDao;
import cn.syo.infrastructure.persistent.po.UserRefreshToken;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UserRepositoryRefreshTokenTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.ofHours(8));
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);
    private static final LocalDateTime FUTURE = NOW.plus(1, ChronoUnit.MILLIS);

    @Test
    void acceptsUnrevokedTokenBeforeExpiry() throws Exception {
        assertEquals(42L, lookup(token(FUTURE, (short) 0)));
    }

    @Test
    void rejectsTokenAtExpiry() throws Exception {
        assertNull(lookup(token(NOW, (short) 0)));
    }

    @Test
    void rejectsExpiredToken() throws Exception {
        assertNull(lookup(token(NOW.minus(1, ChronoUnit.MILLIS), (short) 0)));
    }

    @Test
    void rejectsRevokedTokenEvenBeforeExpiry() throws Exception {
        assertNull(lookup(token(FUTURE, (short) 1)));
    }

    @Test
    void rejectsMissingExpiry() throws Exception {
        assertNull(lookup(token(null, (short) 0)));
    }

    @Test
    void rejectsMissingRevocationStatus() throws Exception {
        assertNull(lookup(token(FUTURE, null)));
    }

    @Test
    void rejectsUnknownToken() throws Exception {
        assertNull(lookup(null));
    }

    private static UserRefreshToken token(LocalDateTime expiresAt, Short revoked) {
        return UserRefreshToken.builder().userId(42L).expiresAt(expiresAt).revoked(revoked).build();
    }

    private static Long lookup(UserRefreshToken token) throws ReflectiveOperationException {
        IUserRefreshTokenDao dao = (IUserRefreshTokenDao) Proxy.newProxyInstance(
                IUserRefreshTokenDao.class.getClassLoader(), new Class<?>[]{IUserRefreshTokenDao.class},
                (proxy, method, args) -> {
                    assertEquals("queryUserRefreshTokenByTokenHash", method.getName());
                    assertEquals("test-hash", args[0]);
                    return token;
                });
        UserRepository repository = new UserRepository(CLOCK);
        Field field = UserRepository.class.getDeclaredField("userRefreshTokenDao");
        field.setAccessible(true);
        field.set(repository, dao);
        return repository.findUserByActivatedRefreshToken("test-hash");
    }
}
