-- 笔记/目录阅读密码、AES 加密存储、临时解锁 token 与认证日志
-- 执行方式：在 mingyang_note_dev 库中执行本文件；重复执行安全。
-- 注意：不要重跑 sql/mingyang_note.sql（会 DROP 现有表）。

-- MySQL 5.7 不支持 ADD COLUMN IF NOT EXISTS，用存储过程保证幂等
DROP PROCEDURE IF EXISTS add_column_if_missing;
DELIMITER //
CREATE PROCEDURE add_column_if_missing(IN tbl VARCHAR(64), IN col VARCHAR(64), IN ddl VARCHAR(500))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tbl AND COLUMN_NAME = col
  ) THEN
    SET @sql = CONCAT('ALTER TABLE `', tbl, '` ADD COLUMN ', ddl);
    PREPARE stmt FROM @sql;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END//
DELIMITER ;

CALL add_column_if_missing('t_note', 'is_locked',
  "is_locked TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否设置阅读密码（0否 1是）' AFTER summary");
CALL add_column_if_missing('t_note', 'password_hash',
  "password_hash VARCHAR(128) DEFAULT NULL COMMENT '阅读密码哈希（pbkdf2）' AFTER is_locked");
CALL add_column_if_missing('t_folder', 'is_locked',
  "is_locked TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否设置阅读密码（0否 1是）' AFTER sort_order");
CALL add_column_if_missing('t_folder', 'password_hash',
  "password_hash VARCHAR(128) DEFAULT NULL COMMENT '阅读密码哈希（pbkdf2）' AFTER is_locked");

-- 摘要列扩容：AES-GCM 密文格式为 ENC:v1:<ivBase64>:<cipherBase64>，
-- 200 字中文摘要加密后约 800+ 字符，原 VARCHAR(500) 会报 Data truncation。
-- MODIFY COLUMN 本身可重复执行，无需 IF NOT EXISTS。
ALTER TABLE `t_note` MODIFY COLUMN `summary`
  VARCHAR(4096) DEFAULT '' COMMENT '摘要（加密笔记存AES密文，故需预留膨胀空间）';
ALTER TABLE `t_note_version` MODIFY COLUMN `summary`
  VARCHAR(4096) DEFAULT '' COMMENT '当时的摘要（加密笔记存AES密文，故需预留膨胀空间）';

DROP PROCEDURE IF EXISTS add_column_if_missing;

-- ===== 1. 用户 AES 密钥：密钥本身用应用主密钥加密保存，不明文落库 =====
CREATE TABLE IF NOT EXISTS t_user_crypto_key (
  user_id VARCHAR(36) NOT NULL COMMENT '用户ID',
  key_cipher VARCHAR(512) NOT NULL COMMENT '用户AES密钥（应用主密钥加密后的密文）',
  key_check VARCHAR(128) NOT NULL COMMENT '用户AES密钥校验值（SHA-256）',
  create_time DATETIME DEFAULT NULL,
  update_time DATETIME DEFAULT NULL,
  PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户笔记加密密钥';

-- ===== 2. 临时解锁 token：只存哈希，不存明文 UUID =====
CREATE TABLE IF NOT EXISTS t_unlock_token (
  id VARCHAR(36) NOT NULL,
  user_id VARCHAR(36) NOT NULL COMMENT '用户ID',
  target_type VARCHAR(16) NOT NULL COMMENT 'note / folder',
  target_id VARCHAR(36) NOT NULL COMMENT '笔记ID或文件夹ID',
  token_hash VARCHAR(128) NOT NULL COMMENT 'UUID token 的 SHA-256',
  expires_at DATETIME NOT NULL COMMENT '过期时间',
  revoked TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已撤销',
  create_time DATETIME DEFAULT NULL,
  update_time DATETIME DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_unlock_token_hash (token_hash),
  KEY idx_unlock_token_user (user_id, target_type, target_id),
  KEY idx_unlock_token_expire (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='阅读密码临时解锁token';

-- ===== 3. 认证/访问日志：每次设置密码、认证成功/失败、访问拒绝都记录 =====
CREATE TABLE IF NOT EXISTS t_access_log (
  id VARCHAR(36) NOT NULL,
  user_id VARCHAR(36) DEFAULT NULL COMMENT '用户ID（匿名文件访问时可能为空）',
  action VARCHAR(32) NOT NULL COMMENT 'SET_PASSWORD/CANCEL_PASSWORD/UNLOCK_SUCCESS/UNLOCK_FAIL/ACCESS_DENIED/SET_KEY/ROTATE_KEY',
  target_type VARCHAR(16) DEFAULT NULL COMMENT 'note / folder / key',
  target_id VARCHAR(36) DEFAULT NULL,
  success TINYINT(1) NOT NULL DEFAULT 0,
  ip VARCHAR(64) DEFAULT NULL,
  user_agent VARCHAR(255) DEFAULT NULL,
  detail VARCHAR(255) DEFAULT NULL,
  create_time DATETIME DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_access_log_user (user_id, create_time),
  KEY idx_access_log_target (target_type, target_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='阅读密码与解锁认证日志';
