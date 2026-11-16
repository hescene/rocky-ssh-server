package cn.syo.domain.user.service.auth.impl;

import cn.syo.domain.user.model.dto.AuthPrincipalDTO;
import cn.syo.domain.user.model.vo.UserAuthProperties;
import cn.syo.types.exception.AppException;
import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.Instant;
import java.util.Optional;

import static cn.syo.types.exception.ExceptionCause.TOKEN_SERVICE_ERROR;

/**
 * @author syo
 * @description JwtToken服务
 * @date 2026-11-08 14:49
 */
@Slf4j
@Service
public class JwtTokenService {

    @Resource
    private UserAuthProperties userAuthProperties;

    /**
     * 加密并生成AccessToken
     * @param userId 用户ID
     * @param username 用户名
     * @return 加密后的accessToken
     */
    public String issue(Long userId, String username) {
        Instant now = Instant.now();
        return JWT.create()
                .withSubject(String.valueOf(userId))
                .withClaim("username", username)
                .withIssuedAt(Date.from(now))
                .withExpiresAt(Date.from(now.plusSeconds(userAuthProperties.getAccessMinutes() * 60L)))
                .sign(algorithm());
    }

    private Algorithm algorithm() {
        String secret = userAuthProperties.getJwtSecret();
        if (StringUtils.isEmpty(secret)) {
            throw new AppException(TOKEN_SERVICE_ERROR);
        }
        return Algorithm.HMAC256(secret);
    }

    /**
     * 用户使用AccessToken认证
     * @param accessToken accessToken
     * @return 认证主体信息
     */
    public Optional<AuthPrincipalDTO> verify(String accessToken) {
        try {
            JWTVerifier verifier = JWT.require(algorithm()).build();
            DecodedJWT jwt = verifier.verify(accessToken);
            return Optional.of(AuthPrincipalDTO.builder()
                    .userId(Long.parseLong(jwt.getSubject()))
                    .username(jwt.getClaim("username").asString()).build());
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
