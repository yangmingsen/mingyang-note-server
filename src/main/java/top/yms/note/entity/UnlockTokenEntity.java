package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Date;

/** 临时解锁 token（数据库只存 token 哈希） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_unlock_token")
public class UnlockTokenEntity extends BaseEntity {
    private String userId;
    private String targetType;
    private String targetId;
    private String tokenHash;
    private Date expiresAt;
    private Integer revoked;
}
