package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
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
    private Integer starred;
    private Integer isDeleted;
    private Date deleteTime;

    @TableField(exist = false)
    private List<String> tagIds;

    @TableField(exist = false)
    private Boolean shared;
}
