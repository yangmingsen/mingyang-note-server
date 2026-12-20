package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 笔记正文版本：t_note 每次正文变化新增一条，对应 t_note 的一次更新 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_note_version")
public class NoteVersionEntity extends BaseEntity {
    private String noteId;
    private String userId;
    private Integer versionNo;
    private String title;
    /** rich_text / markdown / mindmap / whiteboard / sheet；file 类型不产生版本 */
    private String noteType;
    private String content;
    private String summary;
}
