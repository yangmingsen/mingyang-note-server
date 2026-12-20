-- 全局搜索（Lucene）与可选文本识别扩展参数
-- 执行方式：在 mingyang_note_dev 库中执行本文件；所有 INSERT 均可重复执行。

-- Lucene 总开关：关闭后搜索接口返回空结果，笔记生命周期也不再写索引
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'lucene.enabled', 'true',
       '是否启用 Lucene 全局搜索', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'lucene.enabled');

-- 索引目录：建议放在项目外的独立目录，避免代码清理时误删
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'lucene.index.path', 'D:\\TestEnv\\mingyang-note\\index',
       'Lucene 索引文件存储目录', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'lucene.index.path');

-- 启动时若索引目录为空，是否自动从数据库重建全部笔记索引
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'lucene.rebuild-on-empty', 'true',
       '索引为空时是否自动重建全部笔记索引', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'lucene.rebuild-on-empty');

-- 单次搜索最多返回条数
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'lucene.max-results', '50',
       '全局搜索单次最多返回的笔记数', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'lucene.max-results');

-- 单篇笔记写入索引的最大文本长度（字符），避免超大正文拖慢索引
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'lucene.max-index-chars', '500000',
       '单篇笔记写入 Lucene 的最大文本字符数', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'lucene.max-index-chars');

-- OCR 开关：开启后，富文本/Markdown 中的图片会调用 OCR 服务识别文字并写入索引
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'ocr.enabled', 'false',
       '是否启用图片文字识别后写入 Lucene 索引', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'ocr.enabled');

-- OCR 服务地址：对应 ocr-client-api 的 serverBaseUrl
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'ocr.base-url', 'http://127.0.0.1:8010',
       'OCR 服务根地址（recognize/recognize-url/health）', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'ocr.base-url');

-- OCR 调用方标识：写入 X-Caller 请求头，便于识别服务记录来源
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'ocr.caller', 'mingyang-note',
       '调用 OCR 服务时的渠道标识（X-Caller）', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'ocr.caller');

-- 相对图片地址补全前缀：OCR 服务 recognize-url 需要可访问的 http(s) 地址
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'ocr.image-url-prefix', 'http://127.0.0.1:8021',
       '把 /api/files/{id} 补全为可访问 URL 的前缀', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'ocr.image-url-prefix');

-- Tika 文档解析开关：开启后，file 类型笔记通过 Tika 服务提取 docx/xlsx/pdf 等文本
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'tika.enabled', 'false',
       '是否启用 Tika 服务解析文件笔记并写入 Lucene 索引', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'tika.enabled');

-- Tika 服务根地址：代码会在此地址后拼接 api/extractor/text-by-storage-file-id
INSERT INTO t_sys_config (id, config_key, config_value, config_desc, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), 'tika.request-parse-url', 'http://127.0.0.1:8011/',
       'Tika 文本提取服务根地址', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM t_sys_config WHERE config_key = 'tika.request-parse-url');
