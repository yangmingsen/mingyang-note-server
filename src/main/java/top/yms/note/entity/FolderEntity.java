package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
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
    /** 是否设置阅读密码：0否 1是 */
    private Integer isLocked;
    /** 阅读密码哈希，绝不返回给前端 */
    @JsonIgnore
    private String passwordHash;

    @TableField(exist = false)
    private Integer noteCount;

    @TableField(exist = false)
    private List<FolderEntity> children;
}
