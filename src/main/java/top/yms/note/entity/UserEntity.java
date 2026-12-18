package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Date;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_user")
public class UserEntity extends BaseEntity {
    private String username;
    private String password;
    private String nickname;
    private String avatar;
    /** 背景图：fileId（走文件服务器）或 http(s) 外部地址，空表示使用默认背景 */
    private String backgroundImage;
    private String email;
    private String gender;
    private String regionProvince;
    private String regionCity;
    private String signature;
    private String layoutMode;
    private Integer status;
    private Date lastLoginTime;
}
