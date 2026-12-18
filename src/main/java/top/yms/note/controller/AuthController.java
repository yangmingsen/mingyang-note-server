package top.yms.note.controller;

import org.springframework.web.bind.annotation.*;
import top.yms.note.common.R;
import top.yms.note.dto.AuthDTO;
import top.yms.note.service.UserService;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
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
}
