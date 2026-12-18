package top.yms.note.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import top.yms.note.common.R;
import top.yms.note.dto.AuthDTO;
import top.yms.note.service.FileService;
import top.yms.note.service.UserService;
import top.yms.storage.entity.UploadResp;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Set<String> AVATAR_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    private static final long AVATAR_MAX_BYTES = 5L * 1024 * 1024;

    private final UserService userService;
    private final FileService fileService;

    public AuthController(UserService userService, FileService fileService) {
        this.userService = userService;
        this.fileService = fileService;
    }

    @PostMapping("/register")
    public R<Map<String, Object>> register(@RequestBody AuthDTO.RegisterRequest req) {
        return R.ok(userService.register(req));
    }

    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody AuthDTO.LoginRequest req) {
        return R.ok(userService.login(req));
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        return R.ok(userService.toUserInfo(userService.getCurrentUser()));
    }

    @PutMapping("/profile")
    public R<Map<String, Object>> profile(@RequestBody AuthDTO.ProfileRequest req) {
        return R.ok(userService.updateProfile(req));
    }

    @PutMapping("/layout")
    public R<Map<String, Object>> layout(@RequestBody AuthDTO.LayoutRequest req) {
        return R.ok(userService.updateLayout(req.getLayoutMode()));
    }

    /**
     * 上传头像：校验图片类型与大小 → 上传到文件服务器 → 将 fileId 写入 user.avatar。
     */
    @PostMapping("/avatar")
    public R<Map<String, Object>> avatar(@RequestParam("file") MultipartFile file) {
        String userId = userService.getCurrentUser().getId();
        String oldAvatar = userService.getCurrentUser().getAvatar();
        UploadResp resp = fileService.upload(file, AVATAR_MAX_BYTES, AVATAR_TYPES,
                FileService.BIZ_AVATAR, userId);
        Map<String, Object> user = userService.updateAvatar(resp.getFileId());
        // 旧头像不再被引用，同步清理文件服务器与资源记录
        if (oldAvatar != null && !oldAvatar.isBlank()
                && !oldAvatar.startsWith("http") && !oldAvatar.startsWith("/")
                && !oldAvatar.equals(resp.getFileId())) {
            fileService.delete(oldAvatar);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fileId", resp.getFileId());
        result.put("downloadUrl", resp.getDownloadUrl());
        result.put("viewUrl", resp.getViewUrl());
        result.put("accessUrl", "/api/files/" + resp.getFileId());
        result.put("user", user);
        return R.ok(result);
    }
}
