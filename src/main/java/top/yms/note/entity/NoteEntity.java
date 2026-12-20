package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Date;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_note")
public class NoteEntity extends BaseEntity {
    private String userId;
    private String folderId;
    private String title;
    /** 笔记类型：rich_text(富文本) / markdown(Markdown源码) / mindmap(脑图JSON) / whiteboard(白板JSON) / sheet(表格JSON) / file(文件存文件服务器) */
    private String noteType;
    /** 富文本HTML、Markdown源码、脑图/白板/表格JSON；file 类型该字段为空 */
    private String content;
    /** 文件类型笔记：文件服务器 fileId */
    private String fileId;
    /** 文件类型笔记：原始文件名 */
    private String fileName;
    /** 文件类型笔记：字节数 */
    private Long fileSize;
    /** 文件类型笔记：Content-Type */
    private String fileType;
    private String summary;
    /** 是否设置阅读密码：0否 1是 */
    private Integer isLocked;
    /** 阅读密码哈希，绝不返回给前端 */
    @JsonIgnore
    private String passwordHash;
    private Integer starred;
    private Integer isDeleted;
    private Date deleteTime;

    @TableField(exist = false)
    private List<String> tagIds;

    @TableField(exist = false)
    private Boolean shared;

    /** 是否因自身或祖先目录加密而处于锁定状态（仅用于前端展示） */
    @TableField(exist = false)
    private Boolean locked;
}
