package cn.syo.trigger.http.controller;

import cn.syo.api.model.resp.UserInfoVO;
import cn.syo.api.response.Response;
import cn.syo.domain.user.context.AuthContext;
import cn.syo.domain.user.model.dto.UserInfoDTO;
import cn.syo.domain.user.service.info.impl.UserInfoService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import java.util.Objects;

@Slf4j
@RestController
@RequestMapping("/ai-agent/api/v1/user")
@CrossOrigin(origins = "*")
public class UserController {
    @Resource
    private UserInfoService userInfoService;

    @RequestMapping(value = "/info", method = RequestMethod.GET)
    public Response<UserInfoVO> queryUserInfo() {
        // 1. 从线程上下文中获取user id
        Long userId = AuthContext.userId();

        // 2. 验证用户
        if (Objects.isNull(userId)) {
            throw new IllegalArgumentException("用户未登录");
        }

        // 3. 查询用户信息
        UserInfoDTO userInfoDTO = userInfoService.queryUserInfoByUserId(userId);

        UserInfoVO userInfo = UserInfoVO.builder()
                .nickname(userInfoDTO.getNickname())
                .avatar(userInfoDTO.getAvatar())
                .sex(userInfoDTO.getSex())
                .birthday(userInfoDTO.getBirthday())
                .sign(userInfoDTO.getSign())
                .phone(userInfoDTO.getPhone())
                .email(userInfoDTO.getEmail())
                .build();

        return Response.ok(userInfo);
    }

    @RequestMapping(value = "/info", method = RequestMethod.POST)
    public Response<Boolean> updateUserInfo(@RequestBody cn.syo.api.model.req.UserInfoDTO userInfoDTO) {
        // 1. 从线程上下文中获取user id
        Long userId = AuthContext.userId();

        // 2. 验证用户
        if (Objects.isNull(userId)) {
            throw new IllegalArgumentException("用户未登录");
        }

        UserInfoDTO userInfo = UserInfoDTO.builder()
                .userId(userId)
                .nickname(userInfoDTO.getNickname())
                .avatar(userInfoDTO.getAvatar())
                .sex(userInfoDTO.getSex())
                .birthday(userInfoDTO.getBirthday())
                .sign(userInfoDTO.getSign())
                .phone(userInfoDTO.getPhone())
                .email(userInfoDTO.getEmail())
                .build();

        // 3. 查询用户信息
        boolean result = userInfoService.updateUserInfo(userInfo);

        return Response.ok(result);
    }
}
