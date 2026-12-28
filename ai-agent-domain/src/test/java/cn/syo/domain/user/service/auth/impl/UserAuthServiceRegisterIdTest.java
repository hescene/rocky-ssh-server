package cn.syo.domain.user.service.auth.impl;

import cn.syo.domain.user.model.dto.AuthResultDTO;
import cn.syo.domain.user.model.entity.UserEntity;
import cn.syo.domain.user.model.entity.UserInfoEntity;
import cn.syo.domain.user.model.vo.UserAuthProperties;
import cn.syo.domain.user.repository.IUserRepository;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UserAuthServiceRegisterIdTest {

    private static UserAuthService createService(IUserRepository repo) throws Exception {
        UserAuthProperties props = new UserAuthProperties();
        props.setAllowRegister(true);
        props.setJwtSecret("0123456789abcdef0123456789abcdef");
        props.setAccessMinutes(30);
        props.setRefreshDays(7);

        JwtTokenService jwt = new JwtTokenService();
        setField(jwt, "userAuthProperties", props);

        UserAuthService service = new UserAuthService();
        setField(service, "userAuthProperties", props);
        setField(service, "userRepository", repo);
        setField(service, "jwtTokenService", jwt);
        return service;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test
    void newServiceInstanceAfterRestartContinuesPersistedUserIdSequence() throws Exception {
        AtomicLong persistedSeq = new AtomicLong(200_000L);
        Map<String, UserEntity> users = new HashMap<>();

        IUserRepository repo = new IUserRepository() {
            @Override
            public UserEntity queryUserByUsername(String username) {
                return users.get(username);
            }

            @Override
            public void touchDevice(Long userId, String clientId) {}

            @Override
            public boolean saveRefreshToken(Long userId, String refreshTokenHash, LocalDateTime localDateTime) {
                return true;
            }

            @Override
            public void revokeRefreshToken(String refreshTokenHash) {}

            @Override
            public boolean tryConsumeRefreshToken(Long userId, String refreshTokenHash) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Long findUserByActivatedRefreshToken(String refreshTokenHash) {
                return null;
            }

            @Override
            public UserEntity queryUserByUserId(Long userId) {
                return null;
            }

            @Override
            public Long nextUserId() {
                return persistedSeq.incrementAndGet();
            }

            @Override
            public void insert(UserEntity user) {
                users.put(user.getUsername(), user);
            }

            @Override
            public void createUserInfo(UserInfoEntity user) {}

            @Override
            public UserInfoEntity queryUserInfo(Long userId) {
                return null;
            }

            @Override
            public boolean updateUserInfo(UserInfoEntity userInfoEntity) {
                return true;
            }
        };

        UserAuthService beforeRestart = createService(repo);
        AuthResultDTO first = beforeRestart.register("alice_01", "Pass#123456");

        // 模拟服务重启创建新的 UserAuthService 实例
        UserAuthService afterRestart = createService(repo);
        AuthResultDTO second = afterRestart.register("bob_02", "Pass#123456");

        assertEquals(200_001L, first.getUserId());
        assertEquals(200_002L, second.getUserId());
    }
}
