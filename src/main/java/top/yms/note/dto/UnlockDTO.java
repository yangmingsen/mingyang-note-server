package top.yms.note.dto;

import lombok.Data;

@Data
public class UnlockDTO {
    /** note / folder */
    private String targetType;
    private String targetId;
    private String password;
}
