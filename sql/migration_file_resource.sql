-- 迁移：新增文件服务器资源记录表
-- 所有经 storage-sdk 上传的文件（头像 / 编辑器图片 / 附件 / 文件笔记）统一登记到 t_file_resource。
-- 注意：不要重跑 sql/mingyang_note.sql（会 DROP 现有表）。

CREATE TABLE IF NOT EXISTS t_file_resource (
    id            VARCHAR(64)  NOT NULL COMMENT '主键',
    file_id       VARCHAR(128) NOT NULL COMMENT '文件服务器fileId',
    stored_name   VARCHAR(255) DEFAULT NULL COMMENT '文件服务器存储文件名(UUID+扩展名)',
    original_name VARCHAR(255) DEFAULT NULL COMMENT '用户上传时的原始文件名',
    file_size     BIGINT       DEFAULT 0 COMMENT '文件字节数',
    content_type  VARCHAR(128) DEFAULT NULL COMMENT 'Content-Type',
    file_ext      VARCHAR(16)  DEFAULT NULL COMMENT '扩展名(不含点)',
    category      VARCHAR(16)  DEFAULT NULL COMMENT 'image/document/archive/text/other',
    download_url  VARCHAR(512) DEFAULT NULL COMMENT '文件服务器下载地址',
    view_url      VARCHAR(512) DEFAULT NULL COMMENT '文件服务器预览地址',
    access_url    VARCHAR(255) DEFAULT NULL COMMENT '应用内访问地址 /api/files/{fileId}',
    uploader_id   VARCHAR(64)  DEFAULT NULL COMMENT '上传用户ID',
    biz_type      VARCHAR(32)  DEFAULT 'other' COMMENT 'avatar/note_file/editor_image/editor_attachment/markdown_image/other',
    biz_id        VARCHAR(64)  DEFAULT NULL COMMENT '业务对象ID(用户ID/笔记ID等)',
    status        TINYINT(1)   DEFAULT 1 COMMENT '1有效 0已删除',
    delete_time   DATETIME     DEFAULT NULL COMMENT '删除时间',
    create_time   DATETIME     DEFAULT NULL,
    update_time   DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_file_id (file_id),
    KEY idx_uploader (uploader_id, create_time),
    KEY idx_biz (biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件服务器资源记录表';

-- 回填历史头像 fileId（排除本地静态资源 / http 地址 / DataURL）
INSERT INTO t_file_resource
    (id, file_id, stored_name, original_name, file_size, content_type, file_ext, category,
     access_url, uploader_id, biz_type, biz_id, status, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''),
       u.avatar,
       NULL,
       NULL,
       0,
       NULL,
       NULL,
       'image',
       CONCAT('/api/files/', u.avatar),
       u.id,
       'avatar',
       u.id,
       1,
       NOW(),
       NOW()
FROM t_user u
WHERE u.avatar IS NOT NULL
  AND u.avatar <> ''
  AND u.avatar NOT LIKE 'http%'
  AND u.avatar NOT LIKE '/%'
  AND u.avatar NOT LIKE 'data:%'
  AND NOT EXISTS (SELECT 1 FROM t_file_resource r WHERE r.file_id = u.avatar);

-- 回填历史文件笔记的 fileId
INSERT INTO t_file_resource
    (id, file_id, stored_name, original_name, file_size, content_type, file_ext, category,
     access_url, uploader_id, biz_type, biz_id, status, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''),
       n.file_id,
       NULL,
       n.file_name,
       COALESCE(n.file_size, 0),
       n.file_type,
       NULL,
       'other',
       CONCAT('/api/files/', n.file_id),
       n.user_id,
       'note_file',
       n.id,
       1,
       COALESCE(n.create_time, NOW()),
       COALESCE(n.update_time, NOW())
FROM t_note n
WHERE n.note_type = 'file'
  AND n.file_id IS NOT NULL
  AND n.file_id <> ''
  AND NOT EXISTS (SELECT 1 FROM t_file_resource r WHERE r.file_id = n.file_id);
