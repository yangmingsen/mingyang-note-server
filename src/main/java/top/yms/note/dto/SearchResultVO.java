package top.yms.note.dto;

import lombok.Data;

import java.util.Date;

/** 全局搜索命中结果：只返回定位所需字段，不返回笔记正文。 */
@Data
public class SearchResultVO {
    private String noteId;
    private String title;
    /** 标题高亮片段（HTML，已转义原文，仅命中词用 mark 包裹） */
    private String highlightTitle;
    /** 正文/摘要高亮片段（HTML） */
    private String snippet;
    private String noteType;
    private String folderId;
    private String summary;
    private float score;
    private Date updateTime;
}
