-- ============================================================
-- 明阳云笔记 (mingyang-note) 数据库脚本
-- 兼容 MySQL 5.7，字符集 utf8mb4 / utf8mb4_general_ci
-- 默认账号：yms / 123，demo / 123456
-- ============================================================

CREATE DATABASE IF NOT EXISTS mingyang_note_dev
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_general_ci;

USE mingyang_note_dev;

DROP TABLE IF EXISTS t_note_share;
DROP TABLE IF EXISTS t_note_tag;
DROP TABLE IF EXISTS t_tag;
DROP TABLE IF EXISTS t_note;
DROP TABLE IF EXISTS t_file_resource;
DROP TABLE IF EXISTS t_user_state;
DROP TABLE IF EXISTS t_folder;
DROP TABLE IF EXISTS t_user;

-- 用户表
CREATE TABLE t_user (
    id              VARCHAR(36)  NOT NULL COMMENT '主键',
    username        VARCHAR(64)  NOT NULL COMMENT '用户名',
    password        VARCHAR(128) NOT NULL COMMENT 'salt$sha256(salt+password)',
    nickname        VARCHAR(64)  DEFAULT NULL COMMENT '昵称',
    avatar          VARCHAR(512) DEFAULT NULL COMMENT '头像地址',
    background_image VARCHAR(512) DEFAULT NULL COMMENT '背景图：fileId或http(s)地址，空为默认',
    email           VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
    gender          VARCHAR(16)  DEFAULT 'secret' COMMENT '性别 male/female/secret',
    region_province VARCHAR(64)  DEFAULT NULL COMMENT '地区-省',
    region_city     VARCHAR(64)  DEFAULT NULL COMMENT '地区-市',
    signature       VARCHAR(256) DEFAULT NULL COMMENT '个性签名',
    layout_mode     VARCHAR(16)  DEFAULT 'three' COMMENT '布局模式 three/two/one',
    status          TINYINT(1)   DEFAULT 1 COMMENT '1正常 0禁用',
    last_login_time DATETIME     DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户表';

-- 文件夹表（目录树，parent_id = 0 表示根目录）
CREATE TABLE t_folder (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    user_id     VARCHAR(36)  NOT NULL COMMENT '所属用户',
    parent_id   VARCHAR(36)  NOT NULL DEFAULT '0' COMMENT '父文件夹ID，0为根',
    name        VARCHAR(128) NOT NULL COMMENT '文件夹名称',
    sort_order  INT          DEFAULT 0 COMMENT '排序',
    is_locked   TINYINT(1)   DEFAULT 0 COMMENT '是否设置阅读密码',
    password_hash VARCHAR(128) DEFAULT NULL COMMENT '阅读密码哈希(pbkdf2)',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_user_parent (user_id, parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件夹表';

-- 笔记表
CREATE TABLE t_note (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    user_id     VARCHAR(36)  NOT NULL COMMENT '所属用户',
    folder_id   VARCHAR(36)  NOT NULL DEFAULT '0' COMMENT '所在文件夹，0为根目录',
    title       VARCHAR(255) DEFAULT '无标题笔记' COMMENT '标题',
    note_type   VARCHAR(16)  NOT NULL DEFAULT 'rich_text' COMMENT 'rich_text/markdown/mindmap/whiteboard/sheet/file',
    content     LONGTEXT     COMMENT '富文本HTML或Markdown源码；file类型为空',
    file_id     VARCHAR(128) DEFAULT NULL COMMENT 'file类型：文件服务器fileId',
    file_name   VARCHAR(255) DEFAULT NULL COMMENT 'file类型：原始文件名',
    file_size   BIGINT       DEFAULT 0 COMMENT 'file类型：文件字节数',
    file_type   VARCHAR(128) DEFAULT NULL COMMENT 'file类型：Content-Type',
    summary     VARCHAR(4096) DEFAULT '' COMMENT '摘要（加密笔记存AES密文，故需预留膨胀空间）',
    is_locked   TINYINT(1)   DEFAULT 0 COMMENT '是否设置阅读密码',
    password_hash VARCHAR(128) DEFAULT NULL COMMENT '阅读密码哈希(pbkdf2)',
    starred     TINYINT(1)   DEFAULT 0 COMMENT '是否加星',
    is_deleted  TINYINT(1)   DEFAULT 0 COMMENT '是否在回收站',
    delete_time DATETIME     DEFAULT NULL COMMENT '移入回收站时间',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_user_folder (user_id, folder_id),
    KEY idx_user_update (user_id, update_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='笔记表';

-- 笔记正文版本表：仅记录正文存于 t_note.content 的文本笔记（rich_text/markdown）
CREATE TABLE t_note_version (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    note_id     VARCHAR(36)  NOT NULL COMMENT '笔记ID（t_note.id）',
    user_id     VARCHAR(36)  NOT NULL COMMENT '所属用户',
    version_no  INT          NOT NULL DEFAULT 1 COMMENT '该笔记内的版本号，自增',
    title       VARCHAR(255) DEFAULT NULL COMMENT '当时的标题',
    note_type   VARCHAR(16)  NOT NULL DEFAULT 'rich_text' COMMENT 'rich_text/markdown/mindmap/whiteboard/sheet',
    content     LONGTEXT     COMMENT '当时的正文原文',
    summary     VARCHAR(4096) DEFAULT '' COMMENT '当时的摘要（加密笔记存AES密文，故需预留膨胀空间）',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_note_version_note (note_id, version_no),
    KEY idx_note_version_user (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='笔记正文版本表';

-- 文件服务器资源记录表（所有经 storage-sdk 上传的文件都会登记）
CREATE TABLE t_file_resource (
    id            VARCHAR(36)  NOT NULL COMMENT '主键',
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
    uploader_id   VARCHAR(36)  DEFAULT NULL COMMENT '上传用户ID',
    biz_type      VARCHAR(32)  DEFAULT 'other' COMMENT 'avatar/background/note_file/editor_image/editor_attachment/markdown_image/other',
    biz_id        VARCHAR(36)  DEFAULT NULL COMMENT '业务对象ID(用户ID/笔记ID等)',
    status        TINYINT(1)   DEFAULT 1 COMMENT '1有效 0已删除',
    delete_time   DATETIME     DEFAULT NULL COMMENT '删除时间',
    create_time   DATETIME     DEFAULT NULL,
    update_time   DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_file_id (file_id),
    KEY idx_uploader (uploader_id, create_time),
    KEY idx_biz (biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件服务器资源记录表';

-- 用户 UI 状态快照表（每用户一行，与 t_user.id 一致）
CREATE TABLE t_user_state (
    id          VARCHAR(36)  NOT NULL COMMENT '主键，与 t_user.id 一致（每用户一行）',
    state_json  LONGTEXT     COMMENT '前端 UI 状态快照 JSON',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户UI状态快照表';

-- 标签表
CREATE TABLE t_tag (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    user_id     VARCHAR(36)  NOT NULL COMMENT '所属用户',
    name        VARCHAR(64)  NOT NULL COMMENT '标签名',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_name (user_id, name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标签表';

-- 笔记-标签关联表
CREATE TABLE t_note_tag (
    note_id VARCHAR(36) NOT NULL,
    tag_id  VARCHAR(36) NOT NULL,
    PRIMARY KEY (note_id, tag_id),
    KEY idx_tag (tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='笔记标签关联表';

-- 分享表
CREATE TABLE t_note_share (
    id          VARCHAR(36) NOT NULL COMMENT '主键',
    note_id     VARCHAR(36) NOT NULL COMMENT '笔记ID',
    user_id     VARCHAR(36) NOT NULL COMMENT '分享人',
    token       VARCHAR(64) NOT NULL COMMENT '分享令牌',
    expire_time DATETIME    DEFAULT NULL COMMENT '过期时间，NULL不过期',
    view_count  INT         DEFAULT 0 COMMENT '浏览次数',
    create_time DATETIME    DEFAULT NULL,
    update_time DATETIME    DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_token (token),
    KEY idx_note (note_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='笔记分享表';

-- 用户笔记 AES 密钥（明文密钥经应用主密钥加密后保存）
CREATE TABLE t_user_crypto_key (
    user_id     VARCHAR(36) NOT NULL COMMENT '用户ID',
    key_cipher  VARCHAR(512) NOT NULL COMMENT '用户AES密钥密文',
    key_check   VARCHAR(128) NOT NULL COMMENT '用户AES密钥校验值',
    create_time DATETIME DEFAULT NULL,
    update_time DATETIME DEFAULT NULL,
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户笔记加密密钥表';

-- 阅读密码临时解锁token（只存哈希）
CREATE TABLE t_unlock_token (
    id          VARCHAR(36) NOT NULL COMMENT '主键',
    user_id     VARCHAR(36) NOT NULL COMMENT '用户ID',
    target_type VARCHAR(16) NOT NULL COMMENT 'note/folder',
    target_id   VARCHAR(36) NOT NULL COMMENT '笔记ID或文件夹ID',
    token_hash  VARCHAR(128) NOT NULL COMMENT 'token哈希',
    expires_at  DATETIME NOT NULL COMMENT '过期时间',
    revoked     TINYINT(1) DEFAULT 0 COMMENT '是否已撤销',
    create_time DATETIME DEFAULT NULL,
    update_time DATETIME DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_unlock_token_hash (token_hash),
    KEY idx_unlock_token_user (user_id, target_type, target_id),
    KEY idx_unlock_token_expire (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='临时解锁token表';

-- 阅读密码认证/访问日志
CREATE TABLE t_access_log (
    id          VARCHAR(36) NOT NULL COMMENT '主键',
    user_id     VARCHAR(36) DEFAULT NULL COMMENT '用户ID',
    action      VARCHAR(32) NOT NULL COMMENT '动作',
    target_type VARCHAR(16) DEFAULT NULL COMMENT 'note/folder/key',
    target_id   VARCHAR(36) DEFAULT NULL COMMENT '目标ID',
    success     TINYINT(1) DEFAULT 0 COMMENT '是否成功',
    ip          VARCHAR(64) DEFAULT NULL,
    user_agent  VARCHAR(255) DEFAULT NULL,
    detail      VARCHAR(255) DEFAULT NULL,
    create_time DATETIME DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_access_log_user (user_id, create_time),
    KEY idx_access_log_target (target_type, target_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='阅读密码认证日志表';

-- ========================= 示例数据 =========================
INSERT INTO t_user (id, username, password, nickname, layout_mode, status, create_time, update_time) VALUES
('u_yms',  'yms',  'salt_yms_2026$3f7ac86c45c659cb02984d45cadfabf2b90ba38b367a77b4ac009dfdf05d1e96', '明阳', 'three', 1, NOW(), NOW()),
('u_demo', 'demo', 'salt_demo_2026$f4b2ae20bedb34e743527d850d9c759e93dd68d85d74f1b13fabc1e91bbdc595', '体验用户', 'three', 1, NOW(), NOW());

-- 目录树（参考有道云笔记左侧目录）
INSERT INTO t_folder (id, user_id, parent_id, name, sort_order, create_time, update_time) VALUES
('f_office',    'u_yms', '0',        '办公',       1, NOW(), NOW()),
('f_growth',    'u_yms', '0',        '成长',       2, NOW(), NOW()),
('f_github',    'u_yms', '0',        'Github',     3, NOW(), NOW()),
('f_company',   'u_yms', '0',        '公司',       4, NOW(), NOW()),
('f_country',   'u_yms', '0',        '国家',       5, NOW(), NOW()),
('f_economy',   'u_yms', '0',        '经济',       6, NOW(), NOW()),
('f_phone',     'u_yms', '0',        '来自手机',   7, NOW(), NOW()),
('f_other',     'u_yms', '0',        '其他分类',   8, NOW(), NOW()),
('f_math',      'u_yms', '0',        '数学',       9, NOW(), NOW()),
('f_tmp',       'u_yms', '0',        'tmp',       10, NOW(), NOW()),
('f_me',        'u_yms', '0',        '我',        11, NOW(), NOW()),
('f_resource',  'u_yms', '0',        '我的资源',  12, NOW(), NOW()),
('f_work_sub',  'u_yms', 'f_office', '会议纪要',   1, NOW(), NOW()),
('f_demo_root', 'u_demo','0',        '我的笔记',   1, NOW(), NOW());

-- 示例笔记
INSERT INTO t_note (id, user_id, folder_id, title, content, summary, starred, is_deleted, create_time, update_time) VALUES
('n_gogo', 'u_yms', 'f_office', '去去去',
 '<h1>去去去</h1><p>这是一篇示例笔记，记录日常灵感与待办事项。</p><p>支持 <strong>加粗</strong>、<em>斜体</em>、<u>下划线</u>、<span style="color:#e64545">彩色文字</span> 等富文本格式。</p><ul><li>整理本周工作计划</li><li>阅读《深入理解计算机系统》</li><li>完善明阳云笔记功能</li></ul>',
 '这是一篇示例笔记，记录日常灵感与待办事项。', 1, 0, NOW(), NOW()),
('n_wps', 'u_yms', 'f_office', 'WPS',
 '<h1>WPS 使用技巧</h1><p>常用快捷键整理：</p><ol><li>Ctrl + S 保存文档</li><li>Ctrl + B 加粗选中文字</li><li>Ctrl + Shift + F 全局搜索笔记</li></ol>',
 '常用快捷键整理：Ctrl + S 保存、Ctrl + B 加粗……', 0, 0, NOW() - INTERVAL 1 DAY, NOW() - INTERVAL 1 DAY),
('n_cos', 'u_yms', 'f_math', '余弦相似度 Cosine Similarity 相关计算公式',
 '<h1>余弦相似度 Cosine Similarity 相关计算公式</h1><p>余弦相似度，又称为余弦相似性，是通过计算两个向量的夹角余弦值来评估它们的相似度。</p><h2>如何计算</h2><p>两个向量夹角的余弦值为1时，两个向量相似度为1；夹角为90°时相似度为0；夹角为180°时相似度为-1。</p><p>公式：cos(θ) = (A · B) / (||A|| × ||B||)</p>',
 '余弦相似度，又称为余弦相似性，是通过计算两个向量的夹角余弦值来评估它们的相似度。', 1, 0, NOW() - INTERVAL 2 DAY, NOW() - INTERVAL 2 DAY),
('n_readme', 'u_yms', 'f_github', 'README',
 '<h1>明阳云笔记</h1><p>一款模仿有道云笔记的个人云笔记系统，支持多用户、文件夹目录树、富文本编辑、加星、标签、回收站与多栏布局切换。</p><p>快捷键：Ctrl + S 保存，Ctrl + Shift + F 搜索。</p>',
 '一款模仿有道云笔记的个人云笔记系统……', 0, 0, NOW() - INTERVAL 3 DAY, NOW() - INTERVAL 3 DAY),
('n_meeting', 'u_yms', 'f_work_sub', '项目周会纪要',
 '<h1>项目周会纪要</h1><p>时间：本周一上午 10:00</p><p>参会人：研发全体</p><p>议题：</p><ul><li>确认笔记系统一期功能范围</li><li>确定前后端接口规范</li><li>安排下阶段测试计划</li></ul>',
 '时间：本周一上午 10:00，参会人：研发全体……', 0, 0, NOW() - INTERVAL 5 DAY, NOW() - INTERVAL 5 DAY),
('n_demo', 'u_demo', 'f_demo_root', '欢迎使用明阳云笔记',
 '<h1>欢迎使用明阳云笔记</h1><p>这是体验用户 demo 的专属笔记，数据与 yms 账号完全隔离。</p>',
 '这是体验用户 demo 的专属笔记……', 0, 0, NOW(), NOW());

INSERT INTO t_tag (id, user_id, name, create_time) VALUES
('t_work', 'u_yms', '工作', NOW()),
('t_study','u_yms', '学习', NOW()),
('t_todo', 'u_yms', '待办', NOW());

INSERT INTO t_note_tag (note_id, tag_id) VALUES
('n_gogo', 't_todo'),
('n_cos',  't_study'),
('n_meeting', 't_work');
