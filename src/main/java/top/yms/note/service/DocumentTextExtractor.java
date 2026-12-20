package top.yms.note.service;

/** 文档文本抽取扩展点：把文件服务器上的 docx/xlsx/pdf 等交给 Tika 服务解析。 */
public interface DocumentTextExtractor {
    String extractByStorageFileId(String storageFileId);
}
