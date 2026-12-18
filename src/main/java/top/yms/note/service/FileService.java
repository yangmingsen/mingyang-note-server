package top.yms.note.service;

import org.springframework.web.multipart.MultipartFile;
import top.yms.storage.entity.FileMetaVo;
import top.yms.storage.entity.UploadResp;

import java.io.InputStream;
import java.util.Set;

/**
 * 通用文件存储服务（基于 storage-sdk 文件服务器）。
 *
 * <p>作为全局文件设施：头像、富文本图片、附件等任何需要持久化图片/文件的功能都复用本服务。
 * 上传返回 fileId，数据库只保存 fileId；访问时通过 {@link #getStream(String)} 按 fileId 取流。</p>
 */
public interface FileService {

    /** 通用上传：仅做非空与大小校验，不限制文件类型。 */
    UploadResp upload(MultipartFile file);

    /** 带约束上传：可指定最大字节数与允许的内容类型（如头像只允许图片）。 */
    UploadResp upload(MultipartFile file, long maxBytes, Set<String> allowedContentTypes);

    /** 按 fileId 获取文件元信息（含 type/size/name），用于设置响应 Content-Type。 */
    FileMetaVo getMeta(String fileId);

    /** 按 fileId 获取文件输入流。 */
    InputStream getStream(String fileId);

    /** 按 fileId 删除文件。 */
    void delete(String fileId);
}
