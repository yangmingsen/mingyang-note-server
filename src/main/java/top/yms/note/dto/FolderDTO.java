package top.yms.note.dto;

import lombok.Data;

public final class FolderDTO {
    private FolderDTO() {}

    @Data
    public static class SaveRequest {
        private String name;
        private String parentId;
        private Integer sortOrder;
    }
}
