package top.yms.note.dto;

import lombok.Data;

/**
 * 文件笔记文本预览结果。
 * isText=true 时 content 为可显示的文本内容，language 为语法高亮语言标识；
 * isText=false 表示二进制文件，前端展示「不支持展示」占位。
 */
@Data
public class TextPreviewVO {
    /** 是否为可显示的文本文件 */
    private boolean text;
    /** 文本正文（isText=true 时有值） */
    private String content;
    /** 语法高亮语言标识（java/python/javascript/json 等，未知为空字符串） */
    private String language;
    /** 内容是否因超过上限被截断 */
    private boolean truncated;
    /** 文件原始名称 */
    private String fileName;
    /** 判定来源：ext=预设扩展名命中，detect=内容检测命中 */
    private String source;

    public static TextPreviewVO notText(String fileName) {
        TextPreviewVO vo = new TextPreviewVO();
        vo.setText(false);
        vo.setFileName(fileName);
        return vo;
    }
}
