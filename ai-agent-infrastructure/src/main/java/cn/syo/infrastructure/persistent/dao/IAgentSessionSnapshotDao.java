package cn.syo.infrastructure.persistent.dao;

import cn.syo.infrastructure.persistent.po.AgentSessionSnapshot;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * @author syo
 * @description Agent会话历史快照Dao（24.Agent会话历史持久化）。
 * 采用注解SQL，避免依赖各profile的mapper-locations配置。
 * 大小写严格隔离由建表脚本 docs/sql/24-agent-history.sql 中
 * app_id/client_id/session_id 的 utf8mb4_bin 排序规则保证（等值比较与唯一键均二进制精确）。
 * @date 2026-12-27 12:00
 */
@Mapper
public interface IAgentSessionSnapshotDao {

    /**
     * 查询客户端全部未删除会话的元信息（不含payload）
     *
     * @param clientId 客户端ID
     * @return 元信息列表
     */
    @Select("SELECT app_id AS appId, client_id AS clientId, session_id AS sessionId, version " +
            "FROM agent_session_snapshot " +
            "WHERE client_id = #{clientId} AND deleted = 0 " +
            "ORDER BY id")
    List<AgentSessionSnapshot> queryLiveByClientId(@Param("clientId") String clientId);

    /**
     * 按三元组与预期版本查询未删除会话的payload
     *
     * @param appId     应用ID
     * @param clientId  客户端ID
     * @param sessionId 会话ID
     * @param version   预期版本
     * @return payload，不存在/已删除/版本不匹配时为 null
     */
    @Select("SELECT payload FROM agent_session_snapshot " +
            "WHERE app_id = #{appId} AND client_id = #{clientId} AND session_id = #{sessionId} " +
            "AND version = #{version} AND deleted = 0")
    String queryPayload(@Param("appId") String appId,
                        @Param("clientId") String clientId,
                        @Param("sessionId") String sessionId,
                        @Param("version") long version);

    /**
     * 乐观锁更新payload：仅当版本匹配且未删除时生效，版本加1
     *
     * @param appId           应用ID
     * @param clientId        客户端ID
     * @param sessionId       会话ID
     * @param expectedVersion 预期版本
     * @param payload         快照内容
     * @return 受影响行数（0表示乐观锁失败）
     */
    @Update("UPDATE agent_session_snapshot " +
            "SET payload = #{payload}, version = version + 1 " +
            "WHERE app_id = #{appId} AND client_id = #{clientId} AND session_id = #{sessionId} " +
            "AND version = #{expectedVersion} AND deleted = 0")
    int casUpdatePayload(@Param("appId") String appId,
                         @Param("clientId") String clientId,
                         @Param("sessionId") String sessionId,
                         @Param("expectedVersion") long expectedVersion,
                         @Param("payload") String payload);

    /**
     * 新建会话快照，初始存储版本为1。唯一键冲突由调用方捕获处理。
     *
     * @param appId     应用ID
     * @param clientId  客户端ID
     * @param sessionId 会话ID
     * @param payload   快照内容
     * @return 受影响行数
     */
    @Insert("INSERT INTO agent_session_snapshot(app_id, client_id, session_id, version, payload, deleted) " +
            "VALUES(#{appId}, #{clientId}, #{sessionId}, 1, #{payload}, 0)")
    int insertFirstSnapshot(@Param("appId") String appId,
                            @Param("clientId") String clientId,
                            @Param("sessionId") String sessionId,
                            @Param("payload") String payload);

    /**
     * 乐观锁软删除：仅当版本匹配且未删除时置墓碑，版本加1（禁止复活）
     *
     * @param appId           应用ID
     * @param clientId        客户端ID
     * @param sessionId       会话ID
     * @param expectedVersion 预期版本
     * @return 受影响行数（0表示不存在/已删除/版本不匹配）
     */
    @Update("UPDATE agent_session_snapshot " +
            "SET deleted = 1, payload = '', version = version + 1 " +
            "WHERE app_id = #{appId} AND client_id = #{clientId} AND session_id = #{sessionId} " +
            "AND version = #{expectedVersion} AND deleted = 0")
    int casMarkDeleted(@Param("appId") String appId,
                       @Param("clientId") String clientId,
                       @Param("sessionId") String sessionId,
                       @Param("expectedVersion") long expectedVersion);

    /**
     * 统计三元组对应的记录数（含已删除墓碑），用于区分"从未存在"与"乐观锁冲突"
     *
     * @param appId     应用ID
     * @param clientId  客户端ID
     * @param sessionId 会话ID
     * @return 记录数
     */
    @Select("SELECT COUNT(*) FROM agent_session_snapshot " +
            "WHERE app_id = #{appId} AND client_id = #{clientId} AND session_id = #{sessionId}")
    int countByKey(@Param("appId") String appId,
                   @Param("clientId") String clientId,
                   @Param("sessionId") String sessionId);
}
