package cn.syo.domain.user.service.info.impl;

import cn.syo.domain.user.model.dto.UserInfoDTO;
import cn.syo.domain.user.model.entity.UserInfoEntity;
import cn.syo.domain.user.repository.IUserRepository;
import cn.syo.domain.user.service.info.IUserInfoService;
import cn.syo.types.exception.AppException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.Objects;
import static cn.syo.types.exception.ExceptionCause.*;

@Service
public class UserInfoService implements IUserInfoService {

    @Resource
    private IUserRepository userRepository;

    @Override
    public UserInfoDTO queryUserInfoByUserId(Long userId) {
        // 1. 参数校验
        if (Objects.isNull(userId)) {
            throw new AppException(INVALID_VALUE_ERROR);
        }

        // 2. 查询用户信息
        UserInfoEntity userInfoEntity = userRepository.queryUserInfo(userId);
        if (!Objects.isNull(userInfoEntity)) {
            return userInfoEntity.convertToDTO();
        }

        // 3. 如果用户未查询到则先保存再查询
        // sex 列为 NOT NULL，新记录按数据库默认值 2（保密）写入
        UserInfoEntity entity = UserInfoEntity.builder().userId(userId).sex((short) 2).build();
        try {
            userRepository.createUserInfo(entity);
            return entity.convertToDTO();
        } catch (RuntimeException e) {
            // 并发下被其他线程抢先保存时唯一键冲突，回查已有记录
            UserInfoEntity existing = userRepository.queryUserInfo(userId);
            if (!Objects.isNull(existing)) {
                return existing.convertToDTO();
            }
            throw new AppException(USER_INFO_NOT_FOUND);
        }
    }

    @Override
    public boolean updateUserInfo(UserInfoDTO userInfoDTO) {
        if (Objects.isNull(userInfoDTO) || Objects.isNull(userInfoDTO.getUserId())) {
            throw new AppException(INVALID_VALUE_ERROR);
        }

        UserInfoEntity entity = userInfoDTO.convertToEntity();
        if (userRepository.updateUserInfo(entity)) {
            return true;
        }

        // 还没有资料行（未调用过查询接口）时先建默认行再更新
        try {
            userRepository.createUserInfo(
                    UserInfoEntity.builder().userId(userInfoDTO.getUserId()).sex((short) 2).build());
        } catch (RuntimeException e) {
            // 并发建行冲突时忽略，下面重试更新
        }
        return userRepository.updateUserInfo(entity);
    }
}
