package top.yms.note.service;

/** 图片文字识别扩展点。默认实现走 HTTP 调用 OCR 服务，也可替换成 SDK 实现。 */
public interface OcrTextExtractor {

    /** 识别可访问的图片 URL（对应 OCR 服务 /api/ocr/recognize-url）。 */
    String recognizeUrl(String imageUrl);

    /** 识别图片字节流（对应 OCR 服务 /api/ocr/recognize）。 */
    String recognizeBytes(byte[] imageBytes, String fileName);
}
