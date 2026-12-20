package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/** 阅读密码设置/认证/访问拒绝日志 */
@Data
@TableName("t_access_log")
public class AccessLogEntity {
    @TableId(type = IdType.INPUT)
    private String id;
    private String userId;
    private String action;
    private String targetType;
    private String targetId;
    private Integer success;
    private String ip;
    private String userAgent;
    private String detail;
    private Date createTime;
}
