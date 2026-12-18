package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Date;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_note_share")
public class NoteShareEntity extends BaseEntity {
    private String noteId;
    private String userId;
    private String token;
    private Date expireTime;
    private Integer viewCount;
}
