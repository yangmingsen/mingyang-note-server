package top.yms.note.service;

import top.yms.note.dto.AuthDTO;
import top.yms.note.entity.UserEntity;

import java.util.Map;

public interface UserService {
    Map<String, Object> register(AuthDTO.RegisterRequest req);
    Map<String, Object> login(AuthDTO.LoginRequest req);
    UserEntity getCurrentUser();
    Map<String, Object> updateProfile(AuthDTO.ProfileRequest req);
    Map<String, Object> updateAvatar(String fileId);
    /** 设置背景图：可传 fileId 或 http(s) URL，传 null/空表示恢复默认 */
    Map<String, Object> updateBackground(String background);
    Map<String, Object> updateLayout(String layoutMode);
    Map<String, Object> toUserInfo(UserEntity user);
}
