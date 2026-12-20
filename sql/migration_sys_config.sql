-- 迁移：系统参数表（key-value 配置），以后新增可调参数只 INSERT 一行，无需改代码/重新打包。
-- 目前用途：
--   1) PDF 在线预览最大文件大小（pdf.preview.max-size-mb）；
--   2) Office（docx/xlsx/xls/pptx）在线预览最大文件大小（office.preview.max-size-mb）；
--   3) 笔记分享链接有效期（share.expire-days，默认 3 天）。
-- 超过上限时前端不渲染预览、只给下载入口。

CREATE TABLE IF NOT EXISTS t_sys_config (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    config_key  VARCHAR(128) NOT NULL COMMENT '参数键（点分命名，如 pdf.preview.max-size-mb）',
    config_value VARCHAR(512) DEFAULT NULL COMMENT '参数值（字符串，按业务自行解析）',
    config_desc VARCHAR(255) DEFAULT NULL COMMENT '参数说明',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统参数表';

-- PDF 预览大小上限：50MB。调整时直接 UPDATE config_value 即可，前端刷新后生效。
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'pdf.preview.max-size-mb', '50',
       'PDF 在线预览最大文件大小（MB），超过则不支持预览', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'pdf.preview.max-size-mb');

-- Office 预览大小上限：50MB。docx/xlsx/xls/pptx 超过则前端不预览、只给下载入口。
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'office.preview.max-size-mb', '50',
       'Office 在线预览最大文件大小（MB），超过则不支持预览', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'office.preview.max-size-mb');

-- 分享链接有效期：3 天。每次生成/重新生成分享链接时按此值重置 expire_time，改库即时生效。
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'share.expire-days', '3',
       '笔记分享链接有效期（天），到期后匿名访问返回已过期', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'share.expire-days');
