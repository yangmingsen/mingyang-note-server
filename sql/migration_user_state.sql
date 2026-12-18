-- 迁移：用户 UI 状态快照表
-- 前端把布局/当前视图/当前笔记等状态序列化后存浏览器 localStorage，
-- 并定期同步到此表；本地缓存缺失时回源这里恢复现场。
-- 注意：不要重跑 sql/mingyang_note.sql（会 DROP 现有表）。

CREATE TABLE IF NOT EXISTS t_user_state (
    id          VARCHAR(64)  NOT NULL COMMENT '主键，与 t_user.id 一致（每用户一行）',
    state_json  LONGTEXT     COMMENT '前端 UI 状态快照 JSON',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户UI状态快照表';
