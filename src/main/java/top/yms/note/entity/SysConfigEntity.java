package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 系统参数表：key-value 配置，config_key 全局唯一 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_sys_config")
public class SysConfigEntity extends BaseEntity {
    /** 参数键，点分命名，如 pdf.preview.max-size-mb */
    private String configKey;
    /** 参数值（字符串，按业务自行解析） */
    private String configValue;
    /** 参数说明 */
    private String configDesc;
}
