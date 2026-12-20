package top.yms.note.common;

/** 阅读密码/加密相关业务错误码，沿用 BusinessException 的 code 透传机制 */
public final class ErrorCode {
    private ErrorCode() {}

    /** 需要输入阅读密码（或临时 token 无效） */
    public static final int NEED_UNLOCK = 204006;
    /** 阅读密码错误 */
    public static final int INVALID_READ_PASSWORD = 204007;
    /** AES 解密失败 / 加密密钥错误 */
    public static final int INVALID_CRYPTO_KEY = 204008;
}
