package cn.syo.infrastructure.persistent.repository;

import cn.syo.domain.user.model.entity.UserEntity;
import cn.syo.domain.user.model.entity.UserInfoEntity;
import cn.syo.domain.user.repository.IUserRepository;
import cn.syo.infrastructure.persistent.dao.IUserDao;
import cn.syo.infrastructure.persistent.dao.IUserDeviceDao;
import cn.syo.infrastructure.persistent.dao.IUserInfoDao;
import cn.syo.infrastructure.persistent.dao.IUserRefreshTokenDao;
import cn.syo.infrastructure.persistent.po.User;
import cn.syo.infrastructure.persistent.po.UserInfo;
import cn.syo.infrastructure.persistent.po.UserRefreshToken;
import cn.syo.infrastructure.persistent.redis.IRedisService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * @author syo
 * @description 用户领域仓储服务实现
 * @date 2026-11-08 01:32
 */
@Slf4j
@Repository
public class UserRepository implements IUserRepository {

    static final long USER_ID_BASE = 200_000L;
    static final String USER_ID_SEQ_KEY = "rocky:user:id:seq";

    private final AtomicLong fallbackSeq = new AtomicLong(USER_ID_BASE);
    private final Clock clock;

    @Resource
    private IUserDao userDao;

    @Resource
    private IUserDeviceDao userDeviceDao;

    @Resource
    private IUserRefreshTokenDao userRefreshTokenDao;

    @Resource
    private IUserInfoDao userInfoDao;

    @Autowired(required = false)
    private IRedisService redisService;

    public UserRepository() {
        this(Clock.systemDefaultZone());
    }

    UserRepository(Clock clock) {
        this.clock = clock;
    }

    @Override
    public UserEntity queryUserByUsername(String username) {
        User user = userDao.queryUserByUsername(username);

        return user == null ?  null : UserEntity.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .passwordHash(user.getPasswordHash())
                .status(user.getStatus())
                .build();
    }

    @Override
    public void touchDevice(Long userId, String clientId) {
        userDeviceDao.updateUserClientLastSeen(userId, clientId);
    }

    @Override
    public boolean saveRefreshToken(Long userId, String refreshTokenHash, LocalDateTime localDateTime) {
        return userRefreshTokenDao.saveRefreshToken(userId, refreshTokenHash, localDateTime) > 0;
    }

    @Override
    public void revokeRefreshToken(String refreshTokenHash) {
        userRefreshTokenDao.revokeRefreshToken(refreshTokenHash);
    }

    @Override
    public boolean tryConsumeRefreshToken(Long userId, String refreshTokenHash) {
        return userRefreshTokenDao.consumeRefreshToken(userId, refreshTokenHash, LocalDateTime.now(clock)) == 1;
    }

    @Override
    public Long findUserByActivatedRefreshToken(String refreshTokenHash) {
        UserRefreshToken token = userRefreshTokenDao.queryUserRefreshTokenByTokenHash(refreshTokenHash);
        if (token == null || token.getRevoked() == null || token.getRevoked() != 0) {
            return null;
        }
        if (token.getExpiresAt() == null || !token.getExpiresAt().isAfter(LocalDateTime.now(clock))) {
            return null;
        }
        return token.getUserId();
    }

    @Override
    public UserEntity queryUserByUserId(Long userId) {
        User user = userDao.queryUserByUserId(userId);
        return UserEntity.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .passwordHash(user.getPasswordHash())
                .status(user.getStatus())
                .build();
    }

    @Override
    public Long nextUserId() {
        Long dbMax = userDao.queryMaxUserId();
        long floor = Math.max(USER_ID_BASE, dbMax == null ? 0L : dbMax);
        if (redisService != null) {
            try {
                RAtomicLong seq = redisService.getAtomicLong(USER_ID_SEQ_KEY);
                while (true) {
                    long current = seq.get();
                    if (current >= floor || seq.compareAndSet(current, floor)) {
                        break;
                    }
                }
                return seq.incrementAndGet();
            } catch (Exception e) {
                log.warn("⚠️ Redis 分配 userId 失败，降级使用数据库最大 ID 校准的本地序列: {}", e.getMessage());
            }
        }
        fallbackSeq.accumulateAndGet(floor, Math::max);
        return fallbackSeq.incrementAndGet();
    }

    @Override
    public void insert(UserEntity user) {
        User newUser = User.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .passwordHash(user.getPasswordHash())
                .status(user.getStatus())
                .build();
        userDao.insert(newUser);
    }

    @Override
    public void createUserInfo(UserInfoEntity user) {
        UserInfo userInfo = UserInfo.builder()
                .userId(user.getUserId())
                .nickname(user.getNickname())
                .avatar(user.getAvatar())
                .sex(user.getSex())
                .birthday(user.getBirthday())
                .sign(user.getSign())
                .phone(user.getPhone())
                .email(user.getEmail())
                .build();
        userInfoDao.createUserInfo(userInfo);
    }

    @Override
    public UserInfoEntity queryUserInfo(Long userId) {
        UserInfo userInfo = userInfoDao.queryUserInfoById(userId);
        if (userInfo == null) {
            return null;
        }

        return UserInfoEntity.builder()
                .userId(userInfo.getUserId())
                .nickname(userInfo.getNickname())
                .avatar(userInfo.getAvatar())
                .sex(userInfo.getSex())
                .birthday(userInfo.getBirthday())
                .sign(userInfo.getSign())
                .phone(userInfo.getPhone())
                .email(userInfo.getEmail())
                .build();
    }

    @Override
    public boolean updateUserInfo(UserInfoEntity userInfoEntity) {
        if (Objects.isNull(userInfoEntity)) {
            return false;
        }

        if (Objects.isNull(userInfoEntity.getUserId())) {
            return false;
        }

        UserInfo userInfo = UserInfo.builder()
                .userId(userInfoEntity.getUserId())
                .nickname(userInfoEntity.getNickname())
                .avatar(userInfoEntity.getAvatar())
                .sex(userInfoEntity.getSex())
                .birthday(userInfoEntity.getBirthday())
                .sign(userInfoEntity.getSign())
                .phone(userInfoEntity.getPhone())
                .email(userInfoEntity.getEmail())
                .build();

        return userInfoDao.updateUserInfo(userInfo);
    }
}
