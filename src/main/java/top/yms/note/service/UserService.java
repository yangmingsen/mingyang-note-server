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
    Map<String, Object> updateLayout(String layoutMode);
    Map<String, Object> toUserInfo(UserEntity user);
}
