package top.yms.note.dto;

import lombok.Data;

public final class StateDTO {
    private StateDTO() {}

    @Data
    public static class SaveRequest {
        /** 前端 UI 状态快照 JSON 字符串 */
        private String stateJson;
    }
}
