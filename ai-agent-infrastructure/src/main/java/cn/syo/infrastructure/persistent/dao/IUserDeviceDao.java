package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.UserDevice;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/**
 * @author syo
 * @description UserDeviceDao
 * @date 2026-11-08 00:16
 */
@Mapper
public interface IUserDeviceDao {
    /**
     * 查询用户客户端信息
     * @param userId 用户ID
     * @param clientId 客户端ID
     * @return 用户设备信息
     */
    UserDevice queryUserClient(@Param("user_id") Long userId, @Param("client_id") String clientId);

    /**
     * 如果存在则更新LastSeen，如果不存在则插入
     * @param userId 用户ID
     * @param clientId 客户端ID
     */
    void updateUserClientLastSeen(@Param("user_id") Long userId, @Param("client_id") String clientId);
}
