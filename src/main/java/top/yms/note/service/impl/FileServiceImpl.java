package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import top.yms.note.common.BusinessException;
import top.yms.note.dto.TextPreviewVO;
import top.yms.note.entity.FileResourceEntity;
import top.yms.note.mapper.FileResourceMapper;
import top.yms.note.service.FileService;
import top.yms.note.util.UserContext;
import top.yms.storage.client.StorageClient;
import top.yms.storage.entity.FileMetaVo;
import top.yms.storage.entity.UploadResp;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 通用文件存储服务实现。所有文件统一上传到文件服务器，DB 保存 fileId 与资源登记信息。
 */
@Service
public class FileServiceImpl implements FileService {

    /** 默认单文件大小上限：20MB（与 application.yml multipart 配置一致） */
    private static final long DEFAULT_MAX_BYTES = 20L * 1024 * 1024;

    private static final Set<String> DOCUMENT_EXTS = Set.of(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv");
    private static final Set<String> ARCHIVE_EXTS = Set.of("zip", "rar", "7z", "tar", "gz");
    private static final Set<String> TEXT_EXTS = Set.of(
            "md", "markdown", "txt", "rtf", "json", "xml", "html", "htm", "css",
            "js", "ts", "jsx", "tsx", "java", "py", "sql", "sh", "bash", "yaml", "yml",
            "c", "h", "cpp", "hpp", "cc", "cs", "go", "rs", "php", "rb", "kt", "swift",
            "scala", "vue", "ini", "conf", "properties", "csv", "log", "bat", "ps1");

    /** 扩展名 → highlight.js 语言标识（用于前端代码高亮） */
    private static final Map<String, String> LANG_BY_EXT = Map.ofEntries(
            Map.entry("java", "java"), Map.entry("py", "python"), Map.entry("c", "c"),
            Map.entry("h", "c"), Map.entry("cpp", "cpp"), Map.entry("hpp", "cpp"), Map.entry("cc", "cpp"),
            Map.entry("cs", "csharp"), Map.entry("go", "go"), Map.entry("rs", "rust"),
            Map.entry("php", "php"), Map.entry("rb", "ruby"), Map.entry("kt", "kotlin"),
            Map.entry("swift", "swift"), Map.entry("scala", "scala"), Map.entry("js", "javascript"),
            Map.entry("jsx", "javascript"), Map.entry("ts", "typescript"), Map.entry("tsx", "typescript"),
            Map.entry("vue", "xml"), Map.entry("html", "xml"), Map.entry("htm", "xml"),
            Map.entry("xml", "xml"), Map.entry("css", "css"), Map.entry("json", "json"),
            Map.entry("yaml", "yaml"), Map.entry("yml", "yaml"), Map.entry("sql", "sql"),
            Map.entry("sh", "bash"), Map.entry("bash", "bash"), Map.entry("md", "markdown"),
            Map.entry("markdown", "markdown"), Map.entry("ini", "ini"), Map.entry("conf", "ini"),
            Map.entry("properties", "ini"), Map.entry("txt", "plaintext"), Map.entry("rtf", "plaintext"),
            Map.entry("csv", "plaintext"), Map.entry("log", "plaintext"), Map.entry("bat", "dos"),
            Map.entry("ps1", "powershell"));

    /** 文本预览最大读取字节数：2MB，超出截断 */
    private static final int TEXT_PREVIEW_MAX_BYTES = 2 * 1024 * 1024;

    /** Tika 判定为文本型的非 text/* MIME（如 application/json） */
    private static final Set<String> TEXT_LIKE_MIME = Set.of(
            "application/json", "application/xml", "application/javascript", "application/x-javascript",
            "application/x-yaml", "application/sql", "application/x-sh", "application/x-httpd-php");

    private static final Tika TIKA = new Tika();

    @Resource
    private StorageClient storageClient;

    @Resource
    private FileResourceMapper fileResourceMapper;

    @Override
    public UploadResp upload(MultipartFile file) {
        return doUpload(file, DEFAULT_MAX_BYTES, null, BIZ_OTHER, null);
    }

    @Override
    public UploadResp upload(MultipartFile file, long maxBytes, Set<String> allowedContentTypes) {
        return doUpload(file, maxBytes, allowedContentTypes, BIZ_OTHER, null);
    }

    @Override
    public UploadResp upload(MultipartFile file, String bizType, String bizId) {
        return doUpload(file, DEFAULT_MAX_BYTES, null, bizType, bizId);
    }

    @Override
    public UploadResp upload(MultipartFile file, long maxBytes, Set<String> allowedContentTypes,
                             String bizType, String bizId) {
        return doUpload(file, maxBytes, allowedContentTypes, bizType, bizId);
    }

    private UploadResp doUpload(MultipartFile file, long maxBytes, Set<String> allowedContentTypes,
                                String bizType, String bizId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件不能为空");
        }
        if (maxBytes > 0 && file.getSize() > maxBytes) {
            throw new BusinessException("文件大小不能超过 " + (maxBytes / 1024 / 1024) + "MB");
        }
        String contentType = file.getContentType();
        if (allowedContentTypes != null && !allowedContentTypes.isEmpty()
                && (contentType == null || !allowedContentTypes.contains(contentType))) {
            throw new BusinessException("不支持的文件类型：" + contentType);
        }

        String originalName = baseName(file.getOriginalFilename());
        String extWithDot = extOf(contentType, originalName);
        String ext = extWithDot.startsWith(".") ? extWithDot.substring(1) : "";
        String storedName = UUID.randomUUID().toString().replace("-", "") + extWithDot;

        UploadResp resp;
        try {
            resp = storageClient.upload(file.getInputStream(), storedName);
            if (resp == null || resp.getFileId() == null || resp.getFileId().isBlank()) {
                throw new BusinessException("文件上传失败：文件服务未返回 fileId");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("文件上传失败：" + e.getMessage());
        }

        // 上传成功后统一登记资源，任何调用方都不会漏记
        try {
            record(resp, storedName, originalName, file.getSize(), contentType, ext, bizType, bizId);
        } catch (Exception e) {
            safeDestroy(resp.getFileId());
            if (e instanceof BusinessException businessException) throw businessException;
            throw new BusinessException("文件资源登记失败：" + e.getMessage());
        }
        return resp;
    }

    private void record(UploadResp resp, String storedName, String originalName, long fileSize,
                        String contentType, String ext, String bizType, String bizId) {
        FileResourceEntity resource = new FileResourceEntity();
        resource.setFileId(resp.getFileId());
        resource.setStoredName(storedName);
        resource.setOriginalName(originalName);
        resource.setFileSize(fileSize);
        resource.setContentType(contentType);
        resource.setFileExt(ext);
        resource.setCategory(categoryOf(contentType, ext));
        resource.setDownloadUrl(resp.getDownloadUrl());
        resource.setViewUrl(resp.getViewUrl());
        resource.setAccessUrl("/api/files/" + resp.getFileId());
        resource.setUploaderId(UserContext.getUserId());
        resource.setBizType(normalizeBizType(bizType));
        resource.setBizId(normalizeBizId(bizId));
        resource.setStatus(1);
        fileResourceMapper.insert(resource);
    }

    @Override
    public FileMetaVo getMeta(String fileId) {
        try {
            return storageClient.getFileMetaInfo(fileId);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public InputStream getStream(String fileId) {
        try {
            return storageClient.getFileStream(fileId);
        } catch (Exception e) {
            throw new BusinessException("文件读取失败：" + e.getMessage());
        }
    }

    @Override
    public TextPreviewVO readTextPreview(String fileId, String fileName) {
        String name = fileName == null ? "" : fileName;
        String ext = extFromName(name).toLowerCase(Locale.ROOT);
        try (InputStream in = getStream(fileId)) {
            // 读取至上限 +1 字节用于判断是否截断
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            while (total <= TEXT_PREVIEW_MAX_BYTES) {
                int n = in.read(buf, 0, Math.min(buf.length, TEXT_PREVIEW_MAX_BYTES + 1 - total));
                if (n < 0) break;
                if (n == 0) continue;
                bos.write(buf, 0, n);
                total += n;
            }
            boolean truncated = total > TEXT_PREVIEW_MAX_BYTES;
            byte[] bytes = bos.toByteArray();
            if (bytes.length == 0) return TextPreviewVO.notText(name);

            // 用 Tika 基于内容签名检测 MIME（结合文件名辅助判断）
            String mime;
            try {
                mime = TIKA.detect(bytes, name);
            } catch (Exception e) {
                mime = "application/octet-stream";
            }
            boolean knownTextExt = TEXT_EXTS.contains(ext);
            boolean textByTika = mime != null && (mime.startsWith("text/") || TEXT_LIKE_MIME.contains(mime));

            // 预设文本扩展名 或 Tika 判定为文本 → 可读；否则不支持
            if (!knownTextExt && !textByTika) {
                return TextPreviewVO.notText(name);
            }

            TextPreviewVO vo = new TextPreviewVO();
            vo.setText(true);
            vo.setFileName(name);
            vo.setTruncated(truncated);
            vo.setSource(knownTextExt ? "ext" : "detect");
            vo.setLanguage(LANG_BY_EXT.getOrDefault(ext, ""));
            // UTF-8 宽容解码：非法字节替换为 U+FFFD，避免二进制误入时抛异常
            vo.setContent(new String(bytes, StandardCharsets.UTF_8));
            return vo;
        } catch (Exception e) {
            throw new BusinessException("文件文本读取失败：" + e.getMessage());
        }
    }

    private String extFromName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        return name.substring(dot + 1);
    }

    @Override
    public void delete(String fileId) {
        if (fileId == null || fileId.isBlank()) return;
        try {
            storageClient.destroy(fileId);
        } catch (Exception ignored) {
            // 文件服务器删除失败时仍按业务视角标记记录，便于后续人工核对/清理
        }
        Date now = new Date();
        fileResourceMapper.update(null, new LambdaUpdateWrapper<FileResourceEntity>()
                .eq(FileResourceEntity::getFileId, fileId)
                .set(FileResourceEntity::getStatus, 0)
                .set(FileResourceEntity::getDeleteTime, now)
                .set(FileResourceEntity::getUpdateTime, now));
    }

    @Override
    public List<FileResourceEntity> listResources(String bizType, Integer status) {
        String userId = UserContext.getUserId();
        LambdaQueryWrapper<FileResourceEntity> q = new LambdaQueryWrapper<FileResourceEntity>()
                .eq(FileResourceEntity::getUploaderId, userId == null ? "" : userId)
                .orderByDesc(FileResourceEntity::getCreateTime);
        if (bizType != null && !bizType.isBlank()) {
            q.eq(FileResourceEntity::getBizType, bizType.trim().toLowerCase(Locale.ROOT));
        }
        if (status != null) {
            q.eq(FileResourceEntity::getStatus, status);
        }
        return fileResourceMapper.selectList(q);
    }

    private void safeDestroy(String fileId) {
        try {
            storageClient.destroy(fileId);
        } catch (Exception ignored) {
        }
    }

    private String normalizeBizType(String bizType) {
        if (bizType == null || bizType.isBlank()) return BIZ_OTHER;
        String type = bizType.trim().toLowerCase(Locale.ROOT);
        return type.length() > 32 ? type.substring(0, 32) : type;
    }

    private String normalizeBizId(String bizId) {
        if (bizId == null || bizId.isBlank()) return null;
        String id = bizId.trim();
        return id.length() > 64 ? id.substring(0, 64) : id;
    }

    private String baseName(String name) {
        if (name == null) return "";
        String normalized = name.replace('\\', '/');
        return normalized.substring(normalized.lastIndexOf('/') + 1).trim();
    }

    private String extOf(String contentType, String originalName) {
        String ext = "";
        if (originalName != null && originalName.contains(".")) {
            ext = originalName.substring(originalName.lastIndexOf(".")).toLowerCase(Locale.ROOT);
            if (ext.length() <= 6) return ext;
        }
        if (contentType == null) return "";
        return switch (contentType) {
            case "image/png" -> ".png";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            case "image/jpeg" -> ".jpg";
            case "application/pdf" -> ".pdf";
            default -> "";
        };
    }

    private String categoryOf(String contentType, String ext) {
        if (contentType != null && contentType.startsWith("image/")) return "image";
        String e = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        if (DOCUMENT_EXTS.contains(e)) return "document";
        if (ARCHIVE_EXTS.contains(e)) return "archive";
        if (TEXT_EXTS.contains(e)) return "text";
        return "other";
    }
}
