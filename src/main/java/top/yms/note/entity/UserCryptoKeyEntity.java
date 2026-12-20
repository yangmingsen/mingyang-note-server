package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/** 用户笔记 AES 密钥（密文保存） */
@Data
@TableName("t_user_crypto_key")
public class UserCryptoKeyEntity {
    @TableId(value = "user_id", type = IdType.INPUT)
    private String userId;
    private String keyCipher;
    private String keyCheck;
    private Date createTime;
    private Date updateTime;
}
