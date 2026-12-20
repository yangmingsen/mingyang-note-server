package top.yms.note.dto;

import lombok.Data;

@Data
public class CryptoKeyDTO {
    /** 首次设置可为空；更换密钥时必填旧密钥 */
    private String oldKey;
    /** 新的用户 AES 密钥 */
    private String newKey;
}
