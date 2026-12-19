package top.yms.note.service;

import org.springframework.web.multipart.MultipartFile;
import top.yms.note.dto.TextPreviewVO;
import top.yms.note.entity.FileResourceEntity;
import top.yms.storage.entity.FileMetaVo;
import top.yms.storage.entity.UploadResp;

import java.io.InputStream;
import java.util.List;
import java.util.Set;

/**
 * 通用文件存储服务（基于 storage-sdk 文件服务器）。
 *
 * <p>作为全局文件设施：头像、富文本图片、附件、文件笔记等任何需要持久化图片/文件的功能都复用本服务。
 * 上传返回 fileId，数据库只保存 fileId；访问时通过 {@link #getStream(String)} 按 fileId 取流。
 * 每次成功上传都会写入 {@code t_file_resource}，记录 fileId、原始文件名、上传者与业务归属。</p>
 */
public interface FileService {

    String BIZ_AVATAR = "avatar";
    String BIZ_BACKGROUND = "background";
    String BIZ_NOTE_FILE = "note_file";
    String BIZ_EDITOR_IMAGE = "editor_image";
    String BIZ_EDITOR_ATTACHMENT = "editor_attachment";
    String BIZ_MARKDOWN_IMAGE = "markdown_image";
    String BIZ_OTHER = "other";

    /** 通用上传：仅做非空与大小校验，不限制文件类型，业务类型记为 other。 */
    UploadResp upload(MultipartFile file);

    /** 带约束上传：可指定最大字节数与允许的内容类型（如头像只允许图片），业务类型记为 other。 */
    UploadResp upload(MultipartFile file, long maxBytes, Set<String> allowedContentTypes);

    /** 通用上传并登记业务归属。 */
    UploadResp upload(MultipartFile file, String bizType, String bizId);

    /** 带约束上传并登记业务归属。 */
    UploadResp upload(MultipartFile file, long maxBytes, Set<String> allowedContentTypes,
                      String bizType, String bizId);

    /** 按 fileId 获取文件元信息（含 type/size/name），用于设置响应 Content-Type。 */
    FileMetaVo getMeta(String fileId);

    /** 按 fileId 获取文件输入流。 */
    InputStream getStream(String fileId);

    /**
     * 读取文件文本预览：预设文本扩展名直接读取；未知扩展名读取头部字节检测是否文本。
     * 二进制文件返回 isText=false。用于 file 类型笔记的内容展示。
     */
    TextPreviewVO readTextPreview(String fileId, String fileName);

    /** 按 fileId 删除文件，并把资源记录标记为已删除。 */
    void delete(String fileId);

    /** 查询当前登录用户上传的文件资源记录；可按业务类型与状态过滤。 */
    List<FileResourceEntity> listResources(String bizType, Integer status);
}
