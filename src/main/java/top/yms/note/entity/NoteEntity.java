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
    private String content;
    private String summary;
    private Integer starred;
    private Integer isDeleted;
    private Date deleteTime;

    @TableField(exist = false)
    private List<String> tagIds;

    @TableField(exist = false)
    private Boolean shared;
}
