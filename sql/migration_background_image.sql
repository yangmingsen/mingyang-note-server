-- 迁移：用户背景图字段
-- background_image 保存文件服务器 fileId 或 http(s) 外部图片地址；空表示使用系统默认背景。
-- 注意：不要重跑 sql/mingyang_note.sql（会 DROP 现有表）。

ALTER TABLE t_user
    ADD COLUMN background_image VARCHAR(512) DEFAULT NULL COMMENT '背景图：fileId或http(s)地址，空为默认' AFTER avatar;
