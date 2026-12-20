package top.yms.note.dto;

import lombok.Data;

@Data
public class PasswordDTO {
    /** note / folder */
    private String targetType;
    private String targetId;
    private String password;
}
