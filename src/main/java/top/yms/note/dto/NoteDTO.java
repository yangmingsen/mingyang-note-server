package top.yms.note.dto;

import lombok.Data;

import java.util.List;

public final class NoteDTO {
    private NoteDTO() {}

    @Data
    public static class SaveRequest {
        private String title;
        private String content;
        private String summary;
        private String folderId;
        private Integer starred;
        private List<String> tagIds;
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
