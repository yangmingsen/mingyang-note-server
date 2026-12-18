package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("t_note_tag")
public class NoteTagEntity {
    @TableId(value = "note_id", type = com.baomidou.mybatisplus.annotation.IdType.INPUT)
    private String noteId;
    private String tagId;
}
