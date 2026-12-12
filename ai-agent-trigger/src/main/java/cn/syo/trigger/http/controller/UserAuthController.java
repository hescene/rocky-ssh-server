package cn.syo.trigger.http.controller;

import cn.syo.api.model.req.AuthLoginUserReqDTO;
import cn.syo.api.model.req.AuthLogoutReqDTO;
import cn.syo.api.model.req.AuthRefreshTokenReqDTO;
import cn.syo.api.model.req.AuthRegisterUserReqDTO;
import cn.syo.api.model.resp.AuthLoginUserRespVO;
import cn.syo.api.model.resp.AuthRefreshTokenRespVO;
import cn.syo.api.model.resp.AuthRegisterUserRespVO;
import cn.syo.api.response.Response;
import cn.syo.domain.user.model.dto.AuthResultDTO;
import cn.syo.domain.user.service.auth.IUserAuthService;
import cn.syo.types.exception.AppException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.*;

import static cn.syo.types.exception.ExceptionCause.INVALID_VALUE_ERROR;

/**
 * @author syo
 * @description 用户认证Controller
 * @date 2026-11-10 22:12
 */
@Slf4j
@RestController
@RequestMapping("/ai-agent/api/v1/auth")
@CrossOrigin(origins = "*")
public class UserAuthController {

    @Resource
    private IUserAuthService userAuthService;

    @PostMapping("login")
    public Response<AuthLoginUserRespVO> login(@RequestBody AuthLoginUserReqDTO authLoginUserReqDTO) {
        try {
            String username = authLoginUserReqDTO.getUsername();
            String password = authLoginUserReqDTO.getPassword();
            String clientId = authLoginUserReqDTO.getClientId();
            if (StringUtils.isEmpty(username) || StringUtils.isEmpty(password)) {
                throw new AppException(INVALID_VALUE_ERROR);
            }

            AuthResultDTO login = userAuthService.login(username, password, clientId);

            AuthLoginUserRespVO resp = AuthLoginUserRespVO.builder()
                        .accessToken(login.getAccessToken())
                        .refreshToken(login.getRefreshToken())
                        .expiresIn(login.getExpiresIn())
                        .userId(login.getUserId())
                        .username(login.getUsername())
                        .build();
            return Response.ok(resp);

        } catch(AppException e) {
            return Response.fail(e);
        } catch (Exception e) {
            return Response.unknown();
        }
    }

    @PostMapping("refresh_token")
    public Response<AuthRefreshTokenRespVO> refreshToken(@RequestBody AuthRefreshTokenReqDTO authRefreshTokenReqDTO) {
        try {
            String refreshToken = authRefreshTokenReqDTO.getRefreshToken();
            String clientId = authRefreshTokenReqDTO.getClientId();
            if (StringUtils.isEmpty(refreshToken)) {
                throw new AppException(INVALID_VALUE_ERROR);
            }

            AuthResultDTO authResultDTO = userAuthService.refresh(refreshToken, clientId);

            AuthRefreshTokenRespVO resp = AuthRefreshTokenRespVO.builder()
                        .accessToken(authResultDTO.getAccessToken())
                        .refreshToken(authResultDTO.getRefreshToken())
                        .expiresIn(authResultDTO.getExpiresIn())
                        .userId(authResultDTO.getUserId())
                        .username(authResultDTO.getUsername())
                        .build();
            return Response.ok(resp);

        } catch(AppException e) {
            return Response.fail(e);
        } catch (Exception e) {
            return Response.unknown();
        }
    }

    @PostMapping("logout")
    public Response<Boolean> logout(@RequestBody AuthLogoutReqDTO authLogoutReqDTO) {
        try {
            String refreshToken = authLogoutReqDTO.getRefreshToken();
            if (StringUtils.isEmpty(refreshToken)) {
                throw new AppException(INVALID_VALUE_ERROR);
            }

            userAuthService.logout(refreshToken);
            return Response.ok(true);
        } catch(AppException e) {
            return Response.fail(e);
        } catch (Exception e) {
            return Response.unknown();
        }
    }

    @PostMapping("register")
    public Response<AuthRegisterUserRespVO> register(@RequestBody AuthRegisterUserReqDTO authRegisterUserReqDTO) {
        try {
            String username = authRegisterUserReqDTO.getUsername();
            String password = authRegisterUserReqDTO.getPassword();
            if (StringUtils.isEmpty(username) || StringUtils.isEmpty(password)) {
                throw new AppException(INVALID_VALUE_ERROR);
            }

            AuthResultDTO authResultDTO = userAuthService.register(username, password);

            AuthRegisterUserRespVO resp = AuthRegisterUserRespVO.builder()
                        .accessToken(authResultDTO.getAccessToken())
                        .refreshToken(authResultDTO.getRefreshToken())
                        .expiresIn(authResultDTO.getExpiresIn())
                        .userId(authResultDTO.getUserId())
                        .username(authResultDTO.getUsername())
                        .build();
            return Response.ok(resp);

        } catch(AppException e) {
            return Response.fail(e);
        } catch (Exception e) {
            return Response.unknown();
        }
    }
}
