package top.yms.note.service.impl;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import top.yms.note.common.BusinessException;
import top.yms.note.service.FileService;
import top.yms.storage.client.StorageClient;
import top.yms.storage.entity.FileMetaVo;
import top.yms.storage.entity.UploadResp;

import java.io.InputStream;
import java.util.Set;
import java.util.UUID;

/**
 * 通用文件存储服务实现。所有文件统一上传到文件服务器，DB 只保存 fileId。
 */
@Service
public class FileServiceImpl implements FileService {

    /** 默认单文件大小上限：20MB（与 application.yml multipart 配置一致） */
    private static final long DEFAULT_MAX_BYTES = 20L * 1024 * 1024;

    @Resource
    private StorageClient storageClient;

    @Override
    public UploadResp upload(MultipartFile file) {
        return doUpload(file, DEFAULT_MAX_BYTES, null);
    }

    @Override
    public UploadResp upload(MultipartFile file, long maxBytes, Set<String> allowedContentTypes) {
        return doUpload(file, maxBytes, allowedContentTypes);
    }

    private UploadResp doUpload(MultipartFile file, long maxBytes, Set<String> allowedContentTypes) {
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
        String ext = extOf(contentType, file.getOriginalFilename());
        String storedName = UUID.randomUUID().toString().replace("-", "") + ext;
        try {
            UploadResp resp = storageClient.upload(file.getInputStream(), storedName);
            if (resp == null || resp.getFileId() == null) {
                throw new BusinessException("文件上传失败：文件服务未返回 fileId");
            }
            return resp;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("文件上传失败：" + e.getMessage());
        }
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
    public void delete(String fileId) {
        try {
            storageClient.destroy(fileId);
        } catch (Exception ignored) {
        }
    }

    private String extOf(String contentType, String originalName) {
        String ext = "";
        if (originalName != null && originalName.contains(".")) {
            ext = originalName.substring(originalName.lastIndexOf(".")).toLowerCase();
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
}
