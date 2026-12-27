-- =====================================================================
-- 24.Agent会话历史持久化 —— 会话历史快照表
-- 可重复安装：IF NOT EXISTS，重复执行不报错、不改动已有数据。
-- 说明：
--   1. MySQL 为唯一事实来源，Redisson 仅缓存版本化 payload（TTL 过期）。
--   2. app_id / client_id / session_id 使用 utf8mb4_bin 排序规则，
--      等值比较与唯一键均大小写严格隔离（clientId 已含用户身份）。
--   3. version 为乐观锁版本：新建会话首次 save 写入 version=1，
--      每次成功 save/delete 加 1；deleted=1 为墓碑，禁止复活。
-- =====================================================================

CREATE TABLE IF NOT EXISTS `agent_session_snapshot`
(
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `app_id`      VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '应用ID（大小写敏感）',
    `client_id`   VARCHAR(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '客户端ID，已含用户身份（大小写敏感）',
    `session_id`  VARCHAR(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '会话ID（大小写敏感）',
    `version`     BIGINT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本，每次成功写操作加1',
    `payload`     LONGTEXT        NOT NULL COMMENT '会话历史快照内容（JSON）',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '软删除墓碑：0正常 1已删除（禁止复活）',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_app_client_session` (`app_id`, `client_id`, `session_id`),
    KEY `idx_client_deleted` (`client_id`, `deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_bin COMMENT = 'Agent会话历史快照（24.Agent会话历史持久化）';
