package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_folder")
public class FolderEntity extends BaseEntity {
    private String userId;
    private String parentId;
    private String name;
    private Integer sortOrder;

    @TableField(exist = false)
    private Integer noteCount;

    @TableField(exist = false)
    private List<FolderEntity> children;
}
