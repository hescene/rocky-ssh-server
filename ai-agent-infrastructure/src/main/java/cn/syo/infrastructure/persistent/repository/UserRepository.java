package cn.syo.infrastructure.persistent.repository;

import cn.syo.domain.user.model.entity.UserEntity;
import cn.syo.domain.user.repository.IUserRepository;
import cn.syo.infrastructure.persistent.dao.IUserDao;
import cn.syo.infrastructure.persistent.dao.IUserDeviceDao;
import cn.syo.infrastructure.persistent.dao.IUserRefreshTokenDao;
import cn.syo.infrastructure.persistent.po.User;
import cn.syo.infrastructure.persistent.po.UserRefreshToken;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * @author syo
 * @description 用户领域仓储服务实现
 * @date 2026-11-08 01:32
 */
@Repository
public class UserRepository implements IUserRepository {

    @Resource
    private IUserDao userDao;

    @Resource
    private IUserDeviceDao userDeviceDao;

    @Resource
    private IUserRefreshTokenDao userRefreshTokenDao;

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
    public Long findUserByActivatedRefreshToken(String refreshTokenHash) {
        UserRefreshToken userRefreshToken =  userRefreshTokenDao.queryUserRefreshTokenByTokenHash(refreshTokenHash);
        return (userRefreshToken != null && userRefreshToken.getRevoked() != null && userRefreshToken.getRevoked() == 0) ?
                userRefreshToken.getUserId() :
                null;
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
    public void insert(UserEntity user) {
        User newUser = User.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .passwordHash(user.getPasswordHash())
                .status(user.getStatus())
                .build();
        userDao.insert(newUser);
    }
}
