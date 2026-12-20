-- ============================================================
-- 主键/外键 id 字段长度 64 -> 36
-- 雪花算法生成的 id 为 19 位数字；历史 UUID 为 32 位（去横线），
-- 36 足以容纳两者。旧数据保留原值，仅缩短字段定义（最长 32 位，不会截断）。
-- 注意：file_id(128) 是文件服务器 id、token(64) 是 UUID 令牌，均不在本次范围。
-- ============================================================

USE mingyang_note_dev;

ALTER TABLE t_user          MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键';
ALTER TABLE t_folder        MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键',
                            MODIFY COLUMN user_id    VARCHAR(36) NOT NULL COMMENT '所属用户',
                            MODIFY COLUMN parent_id  VARCHAR(36) NOT NULL DEFAULT '0' COMMENT '父文件夹ID，0为根';
ALTER TABLE t_note          MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键',
                            MODIFY COLUMN user_id    VARCHAR(36) NOT NULL COMMENT '所属用户',
                            MODIFY COLUMN folder_id  VARCHAR(36) NOT NULL DEFAULT '0' COMMENT '所在文件夹，0为根目录';
ALTER TABLE t_note_version  MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键',
                            MODIFY COLUMN note_id    VARCHAR(36) NOT NULL COMMENT '笔记ID（t_note.id）',
                            MODIFY COLUMN user_id    VARCHAR(36) NOT NULL COMMENT '所属用户';
ALTER TABLE t_file_resource MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键',
                            MODIFY COLUMN uploader_id VARCHAR(36) DEFAULT NULL COMMENT '上传用户ID',
                            MODIFY COLUMN biz_id     VARCHAR(36) DEFAULT NULL COMMENT '业务对象ID(用户ID/笔记ID等)';
ALTER TABLE t_user_state    MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键，与 t_user.id 一致（每用户一行）';
ALTER TABLE t_tag           MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键',
                            MODIFY COLUMN user_id    VARCHAR(36) NOT NULL COMMENT '所属用户';
ALTER TABLE t_note_tag      MODIFY COLUMN note_id    VARCHAR(36) NOT NULL,
                            MODIFY COLUMN tag_id     VARCHAR(36) NOT NULL;
ALTER TABLE t_note_share    MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键',
                            MODIFY COLUMN note_id    VARCHAR(36) NOT NULL COMMENT '笔记ID',
                            MODIFY COLUMN user_id    VARCHAR(36) NOT NULL COMMENT '分享人';
ALTER TABLE t_sys_config    MODIFY COLUMN id         VARCHAR(36) NOT NULL COMMENT '主键';
