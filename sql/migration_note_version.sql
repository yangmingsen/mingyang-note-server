-- 笔记正文版本表：仅记录 rich_text / markdown 等存于 t_note.content 的文本笔记。
-- 每次新建或正文发生变化的保存都会新增一条；file 类型笔记不记录。
CREATE TABLE IF NOT EXISTS t_note_version (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    note_id     VARCHAR(36)  NOT NULL COMMENT '笔记ID（t_note.id）',
    user_id     VARCHAR(36)  NOT NULL COMMENT '所属用户',
    version_no  INT          NOT NULL DEFAULT 1 COMMENT '该笔记内的版本号，自增',
    title       VARCHAR(255) DEFAULT NULL COMMENT '当时的标题',
    note_type   VARCHAR(16)  NOT NULL DEFAULT 'rich_text' COMMENT 'rich_text/markdown/mindmap/whiteboard/sheet',
    content     LONGTEXT     COMMENT '当时的正文原文（富文本HTML或Markdown源码）',
    summary     VARCHAR(500) DEFAULT '' COMMENT '当时的摘要',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_note_version_note (note_id, version_no),
    KEY idx_note_version_user (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='笔记正文版本表';
