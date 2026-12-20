package top.yms.note.dto;

import lombok.Data;

import java.util.List;

public final class NoteDTO {
    private NoteDTO() {}

    @Data
    public static class SaveRequest {
        private String title;
        /** rich_text / markdown / mindmap / whiteboard / sheet / file，不传默认 rich_text */
        private String noteType;
        private String content;
        private String summary;
        private String folderId;
        private Integer starred;
        private List<String> tagIds;
        /** 替换 file 类型笔记时传入的新文件信息 */
        private String fileId;
        private String fileName;
        private Long fileSize;
        private String fileType;
    }

    @Data
    public static class MoveRequest {
        private String folderId;
    }

    @Data
    public static class StarRequest {
        private Integer starred;
    }

    @Data
    public static class TagsRequest {
        private List<String> tagIds;
    }
}
