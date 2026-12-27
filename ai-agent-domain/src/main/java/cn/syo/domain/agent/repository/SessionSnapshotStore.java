package cn.syo.domain.agent.repository;

import java.util.List;
import java.util.Optional;

/**
 * @author syo
 * @description Agent 会话历史快照仓储（24.Agent会话历史持久化）。
 * MySQL 为唯一事实来源；appId、clientId、sessionId 三元组大小写严格隔离，
 * clientId 已含用户身份，仓储不再额外拼接用户信息。
 * <p>
 * 版本契约：Meta.version 是调用方持有的"当前预期版本"。
 * 新建会话传 0；每次 save 成功后存储版本加 1（调用方以 meta.version()+1 继续持有）。
 * 当前版本可通过 list 重新获取。
 * @date 2026-12-27 12:00
 */
public interface SessionSnapshotStore {

    /**
     * 会话快照元信息
     *
     * @param appId     应用ID（大小写敏感）
     * @param clientId  客户端ID，已含用户身份（大小写敏感）
     * @param sessionId 会话ID（大小写敏感）
     * @param version   当前预期版本，新建会话为 0
     */
    record Meta(String appId, String clientId, String sessionId, long version) {
    }

    /**
     * 查询客户端当前全部未删除会话的元信息（含当前版本），不含快照内容。
     *
     * @param clientId 客户端ID
     * @return 元信息列表，无会话时为空列表
     */
    List<Meta> list(String clientId);

    /**
     * 按预期版本加载快照内容。仅当会话存在、未删除且存储版本等于 meta.version 时返回内容，
     * 否则（不存在/已删除/版本不匹配）返回 Optional.empty()，不抛异常。
     *
     * @param meta 会话元信息（含预期版本）
     * @return 快照 payload
     */
    Optional<String> load(Meta meta);

    /**
     * 乐观锁保存快照：存储版本等于 meta.version 时写入 payload 并将版本加 1；
     * meta.version 为 0 且会话从未存在时执行新建。
     * 版本不匹配、并发新建冲突、或对已删除会话写入（禁止复活）时抛出
     * org.springframework.dao.OptimisticLockingFailureException。
     *
     * @param meta    会话元信息（含预期版本）
     * @param payload 快照内容，不允许为 null
     */
    void save(Meta meta, String payload);

    /**
     * 乐观锁删除（软删除，保留墓碑以禁止复活）：仅当会话存在、未删除且存储版本等于
     * meta.version 时删除成功。不存在、已删除或版本不匹配返回 false，不抛异常。
     *
     * @param meta 会话元信息（含预期版本）
     * @return 本次调用是否删除成功
     */
    boolean delete(Meta meta);
}
