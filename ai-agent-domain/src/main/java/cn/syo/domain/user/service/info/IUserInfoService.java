package cn.syo.domain.user.service.info;

import cn.syo.domain.user.model.dto.UserInfoDTO;
import cn.syo.domain.user.model.entity.UserInfoEntity;

/**
 * @author syo
 * @description 用户信息接口服务
 * @date 2026-12-12 20:44
 */
public interface IUserInfoService {
    /**
     * 查询用户信息
     * @param userId 用户ID
     * @return 用户信息
     */
    UserInfoDTO queryUserInfoByUserId(Long userId);

    /**
     * 更新用户信息
     * @param userInfoDTO 用户信息
     * @return 结果
     */
    boolean updateUserInfo(UserInfoDTO userInfoDTO);
}
