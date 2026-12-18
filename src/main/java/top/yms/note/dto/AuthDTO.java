package top.yms.note.dto;

import lombok.Data;

public final class AuthDTO {
    private AuthDTO() {}

    @Data
    public static class LoginRequest {
        private String username;
        private String password;
    }

    @Data
    public static class RegisterRequest {
        private String username;
        private String password;
        private String nickname;
        private String email;
    }

    @Data
    public static class LayoutRequest {
        private String layoutMode;
    }

    @Data
    public static class ProfileRequest {
        private String nickname;
        private String avatar;
        /** 背景图：fileId 或 http(s) 地址；传空字符串表示恢复默认背景 */
        private String backgroundImage;
        private String email;
        private String gender;
        private String regionProvince;
        private String regionCity;
        private String signature;
    }
}
