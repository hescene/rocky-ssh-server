package cn.syo.domain.user.service.auth.impl;

import cn.syo.domain.user.model.dto.AuthResultDTO;
import cn.syo.domain.user.model.entity.UserEntity;
import cn.syo.domain.user.model.vo.UserAuthProperties;
import cn.syo.domain.user.repository.IUserRepository;
import cn.syo.domain.user.service.auth.IUserAuthService;
import cn.syo.types.exception.AppException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import static cn.syo.types.exception.ExceptionCause.*;

/**
 * @author syo
 * @description 用户认证服务
 * @date 2026-11-08 00:58
 */
@Slf4j
@Service
public class UserAuthService implements IUserAuthService {

    // 密码编码器
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Resource
    private UserAuthProperties userAuthProperties;

    @Resource
    private IUserRepository userRepository;

    @Resource
    private JwtTokenService jwtTokenService;

    public AuthResultDTO login(String username, String password, String clientId) {
        // 查询是否存在用户，如果不存在则登录失败
        UserEntity userEntity = userRepository.queryUserByUsername(username);

        // 账号错误
        if (userEntity == null || userEntity.getStatus() == null || userEntity.getStatus() != 1) {
            throw new AppException(USERNAME_PASSWORD_ERROR);
        }

        // 密码错误
        if (!passwordEncoder.matches(password, userEntity.getPasswordHash())) {
            throw new AppException(USERNAME_PASSWORD_ERROR);
        }

        // 登录成功则更新Client last_seen
        if (!StringUtils.isEmpty(clientId)) {
            userRepository.touchDevice(userEntity.getUserId(), clientId);
        }

        return issuePair(userEntity);
    }

    @Override
    @Transactional
    public AuthResultDTO refresh(String refreshToken, String clientId) {
        if (StringUtils.isEmpty(refreshToken)) {
            throw new AppException(TOKEN_EXPIRES_ERROR);
        }

        String refreshTokenHash = DigestUtils.sha256Hex(refreshToken);

        // 寻找有效的refreshTokenHash
        Long userId = userRepository.findUserByActivatedRefreshToken(refreshTokenHash);
        if (Objects.equals(userId, null)) {
            throw new AppException(TOKEN_EXPIRES_ERROR);
        }

        // 查找用户是否有效
        UserEntity user =  userRepository.queryUserByUserId(userId);
        if (Objects.equals(user, null) || Objects.equals(user.getStatus(), null) || user.getStatus() != 1) {
            throw new AppException(USER_ACCOUNT_DISABLE);
        }

        // 并发请求可能都通过了查询，只有成功作废旧令牌的请求才能继续签发。
        if (!userRepository.tryConsumeRefreshToken(userId, refreshTokenHash)) {
            throw new AppException(TOKEN_EXPIRES_ERROR);
        }
        if (!StringUtils.isEmpty(clientId)) {
            userRepository.touchDevice(userId, clientId);
        }

        return issuePair(user);
    }

    public void logout(String refreshToken) {
        if (StringUtils.isEmpty(refreshToken)) {
            return ;
        }

        userRepository.revokeRefreshToken(DigestUtils.sha256Hex(refreshToken));
    }

    @Override
    public AuthResultDTO register(String username, String password) {
        if (!userAuthProperties.isAllowRegister()) {
            throw new AppException(REGISTER_CLOSED);
        }
        if (username == null || username.length() < 3 || username.length() > 32) {
            throw new AppException(USERNAME_UNFAIR);
        }
        if (password == null || password.length() < 8) {
            throw new AppException(PASSWORD_UNFAIR);
        }
        if (userRepository.queryUserByUsername(username) != null) {
            throw new AppException(USERNAME_EXIST_ERROR);
        }
        UserEntity user = UserEntity.builder()
                .username(username)
                .userId(genUserId())
                .passwordHash(passwordEncoder.encode(password))
                .status((short) 1)
                .build();
        userRepository.insert(user);
        return issuePair(user);
    }

    private AuthResultDTO issuePair(UserEntity userEntity) {
        String accessToken = jwtTokenService.issue(userEntity.getUserId(), userEntity.getUsername());
        String refreshToken = UUID.randomUUID().toString().replace("-", "");
        boolean result = userRepository.saveRefreshToken(
                userEntity.getUserId(),
                DigestUtils.sha256Hex(refreshToken),
                LocalDateTime.now().plusDays(userAuthProperties.getRefreshDays()));

        if (!result) {
            throw new AppException(AUTH_SERVICE_ERROR);
        }

        return AuthResultDTO.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .expiresIn(userAuthProperties.getAccessMinutes() * 60L)
                .userId(userEntity.getUserId())
                .username(userEntity.getUsername())
                .build();
    }

    private Long genUserId() {
        return userRepository.nextUserId();
    }
}
