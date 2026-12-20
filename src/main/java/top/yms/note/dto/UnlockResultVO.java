package top.yms.note.dto;

import lombok.Data;

import java.util.Date;

@Data
public class UnlockResultVO {
    private String token;
    private Date expiresAt;
    private String targetType;
    private String targetId;
}
