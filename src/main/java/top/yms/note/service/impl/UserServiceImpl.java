package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.yms.note.common.BusinessException;
import top.yms.note.dto.AuthDTO;
import top.yms.note.entity.FolderEntity;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.UserEntity;
import top.yms.note.mapper.FolderMapper;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.mapper.UserMapper;
import top.yms.note.service.UserService;
import top.yms.note.util.JwtUtil;
import top.yms.note.util.PasswordUtil;
import top.yms.note.util.UserContext;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;
    private final FolderMapper folderMapper;
    private final NoteMapper noteMapper;
    private final JwtUtil jwtUtil;

    public UserServiceImpl(UserMapper userMapper, FolderMapper folderMapper,
                           NoteMapper noteMapper, JwtUtil jwtUtil) {
        this.userMapper = userMapper;
        this.folderMapper = folderMapper;
        this.noteMapper = noteMapper;
        this.jwtUtil = jwtUtil;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> register(AuthDTO.RegisterRequest req) {
        String username = req.getUsername() == null ? "" : req.getUsername().trim();
        String password = req.getPassword() == null ? "" : req.getPassword();
        if (username.length() < 2 || username.length() > 32) {
            throw new BusinessException("用户名长度需在 2~32 位之间");
        }
        if (password.length() < 4) {
            throw new BusinessException("密码长度不能少于 4 位");
        }
        Long count = userMapper.selectCount(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, username));
        if (count != null && count > 0) {
            throw new BusinessException(409, "用户名已存在");
        }

        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPassword(PasswordUtil.encode(password));
        user.setNickname(req.getNickname() == null || req.getNickname().isBlank() ? username : req.getNickname().trim());
        user.setEmail(req.getEmail());
        user.setAvatar("");
        user.setLayoutMode("three");
        user.setStatus(1);
        user.setLastLoginTime(new Date());
        userMapper.insert(user);

        // 初始化默认文件夹与欢迎笔记
        FolderEntity folder = new FolderEntity();
        folder.setUserId(user.getId());
        folder.setParentId("0");
        folder.setName("我的笔记");
        folder.setSortOrder(1);
        folderMapper.insert(folder);

        NoteEntity note = new NoteEntity();
        note.setUserId(user.getId());
        note.setFolderId(folder.getId());
        note.setTitle("欢迎使用明阳云笔记");
        note.setContent("<h1>欢迎使用明阳云笔记</h1><p>在这里记录灵感、整理资料，支持富文本编辑、文件夹目录树、加星、标签与回收站。</p><p>快捷键：<strong>Ctrl + S</strong> 保存，<strong>Ctrl + Shift + F</strong> 搜索。</p>");
        note.setSummary("在这里记录灵感、整理资料，支持富文本编辑、文件夹目录树、加星、标签与回收站。");
        note.setStarred(0);
        note.setIsDeleted(0);
        noteMapper.insert(note);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", jwtUtil.generateToken(user.getId(), user.getUsername()));
        result.put("user", toUserInfo(user));
        return result;
    }

    @Override
    public Map<String, Object> login(AuthDTO.LoginRequest req) {
        String username = req.getUsername() == null ? "" : req.getUsername().trim();
        String password = req.getPassword() == null ? "" : req.getPassword();
        if (username.isEmpty() || password.isEmpty()) {
            throw new BusinessException("用户名和密码不能为空");
        }

        UserEntity user = userMapper.selectOne(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, username)
                .last("LIMIT 1"));
        if (user == null || !PasswordUtil.matches(password, user.getPassword())) {
            throw new BusinessException(401, "用户名或密码错误");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BusinessException(403, "账号已被禁用");
        }
        user.setLastLoginTime(new Date());
        userMapper.updateById(user);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", jwtUtil.generateToken(user.getId(), user.getUsername()));
        result.put("user", toUserInfo(user));
        return result;
    }

    @Override
    public UserEntity getCurrentUser() {
        String userId = UserContext.getUserId();
        UserEntity user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "用户不存在");
        }
        return user;
    }

    @Override
    public Map<String, Object> updateProfile(AuthDTO.ProfileRequest req) {
        UserEntity user = getCurrentUser();
        if (req.getNickname() != null && !req.getNickname().isBlank()) {
            user.setNickname(req.getNickname().trim());
        }
        if (req.getAvatar() != null) {
            user.setAvatar(req.getAvatar());
        }
        if (req.getBackgroundImage() != null) {
            // 用空串而非 null：MyBatis-Plus updateById 默认忽略 null 字段，空串才能持久化"恢复默认"
            user.setBackgroundImage(req.getBackgroundImage().isBlank() ? "" : req.getBackgroundImage().trim());
        }
        if (req.getEmail() != null) {
            user.setEmail(req.getEmail());
        }
        if (req.getGender() != null) {
            user.setGender(req.getGender());
        }
        if (req.getRegionProvince() != null) {
            user.setRegionProvince(req.getRegionProvince());
        }
        if (req.getRegionCity() != null) {
            user.setRegionCity(req.getRegionCity());
        }
        if (req.getSignature() != null) {
            user.setSignature(req.getSignature());
        }
        userMapper.updateById(user);
        return toUserInfo(user);
    }

    @Override
    public Map<String, Object> updateAvatar(String fileId) {
        if (fileId == null || fileId.isBlank()) {
            throw new BusinessException("头像 fileId 不能为空");
        }
        UserEntity user = getCurrentUser();
        user.setAvatar(fileId);
        userMapper.updateById(user);
        return toUserInfo(user);
    }

    @Override
    public Map<String, Object> updateBackground(String background) {
        UserEntity user = getCurrentUser();
        user.setBackgroundImage(background == null || background.isBlank() ? "" : background.trim());
        userMapper.updateById(user);
        return toUserInfo(user);
    }

    @Override
    public Map<String, Object> updateLayout(String layoutMode) {
        if (!Set.of("three", "two", "one").contains(layoutMode)) {
            throw new BusinessException("不支持的布局模式");
        }
        UserEntity user = getCurrentUser();
        user.setLayoutMode(layoutMode);
        userMapper.updateById(user);
        return toUserInfo(user);
    }

    @Override
    public Map<String, Object> toUserInfo(UserEntity user) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("id", user.getId());
        info.put("username", user.getUsername());
        info.put("nickname", user.getNickname());
        info.put("avatar", user.getAvatar());
        info.put("backgroundImage", user.getBackgroundImage());
        info.put("email", user.getEmail());
        info.put("gender", user.getGender() == null ? "secret" : user.getGender());
        info.put("regionProvince", user.getRegionProvince());
        info.put("regionCity", user.getRegionCity());
        info.put("signature", user.getSignature());
        info.put("layoutMode", user.getLayoutMode());
        return info;
    }
}
