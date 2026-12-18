package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Date;

/**
 * 文件服务器资源记录。
 *
 * <p>所有经 storage-sdk 上传的文件都会在此登记一行，便于追溯 fileId、原始文件名、
 * 上传者、业务归属与生命周期（有效/已删除）。二进制本身仍只存文件服务器。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_file_resource")
public class FileResourceEntity extends BaseEntity {

    /** 文件服务器返回的 fileId */
    private String fileId;
    /** 文件服务器实际存储文件名（UUID + 扩展名） */
    private String storedName;
    /** 用户上传时的原始文件名 */
    private String originalName;
    /** 文件字节数 */
    private Long fileSize;
    /** 原始 Content-Type */
    private String contentType;
    /** 扩展名（不含点） */
    private String fileExt;
    /** 归类：image/document/archive/text/other */
    private String category;
    /** 文件服务器下载地址 */
    private String downloadUrl;
    /** 文件服务器预览地址 */
    private String viewUrl;
    /** 应用内访问地址：/api/files/{fileId} */
    private String accessUrl;
    /** 上传用户 ID */
    private String uploaderId;
    /** 业务类型：avatar/note_file/editor_image/editor_attachment/markdown_image/other */
    private String bizType;
    /** 业务对象 ID（头像为用户ID，文件笔记为笔记ID） */
    private String bizId;
    /** 1=有效，0=已删除 */
    private Integer status;
    private Date deleteTime;
}
