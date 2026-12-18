package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_tag")
public class TagEntity extends BaseEntity {
    private String userId;
    private String name;

    @TableField(exist = false)
    private Integer noteCount;
}
