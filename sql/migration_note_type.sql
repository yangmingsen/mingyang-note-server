-- 迁移：支持富文本 / Markdown / 文件三类笔记
-- 文本类（rich_text/markdown）正文仍存 MySQL 的 content 字段；
-- 文件类（file）二进制存文件服务器，MySQL 只保存 fileId 与元数据。
-- 注意：不要重跑 sql/mingyang_note.sql（会 DROP 现有表）。

ALTER TABLE t_note
    ADD COLUMN note_type VARCHAR(16) NOT NULL DEFAULT 'rich_text' COMMENT 'rich_text/markdown/mindmap/whiteboard/sheet/file' AFTER title,
    ADD COLUMN file_id   VARCHAR(128) DEFAULT NULL COMMENT 'file类型：文件服务器fileId' AFTER content,
    ADD COLUMN file_name VARCHAR(255) DEFAULT NULL COMMENT 'file类型：原始文件名' AFTER file_id,
    ADD COLUMN file_size BIGINT DEFAULT 0 COMMENT 'file类型：文件字节数' AFTER file_name,
    ADD COLUMN file_type VARCHAR(128) DEFAULT NULL COMMENT 'file类型：Content-Type' AFTER file_size;
