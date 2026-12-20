package top.yms.note.controller;

import org.springframework.web.bind.annotation.*;
import top.yms.note.common.R;
import top.yms.note.dto.CryptoKeyDTO;
import top.yms.note.dto.PasswordDTO;
import top.yms.note.dto.UnlockDTO;
import top.yms.note.dto.UnlockResultVO;
import top.yms.note.service.CryptoKeyService;
import top.yms.note.service.NoteAccessService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 阅读密码、临时解锁 token 与用户 AES 密钥设置 */
@RestController
@RequestMapping("/api/access")
public class AccessController {

    private final NoteAccessService noteAccessService;
    private final CryptoKeyService cryptoKeyService;

    public AccessController(NoteAccessService noteAccessService, CryptoKeyService cryptoKeyService) {
        this.noteAccessService = noteAccessService;
        this.cryptoKeyService = cryptoKeyService;
    }

    @PostMapping("/encrypt")
    public R<Void> encrypt(@RequestBody PasswordDTO req) {
        noteAccessService.encrypt(req.getTargetType(), req.getTargetId());
        return R.ok();
    }

    @PostMapping("/password")
    public R<Void> setPassword(@RequestBody PasswordDTO req) {
        noteAccessService.setPassword(req.getTargetType(), req.getTargetId(), req.getPassword());
        return R.ok();
    }

    @DeleteMapping("/password")
    public R<Void> cancelPassword(@RequestBody PasswordDTO req) {
        noteAccessService.cancelPassword(req.getTargetType(), req.getTargetId(), req.getPassword());
        return R.ok();
    }

    @PostMapping("/unlock")
    public R<UnlockResultVO> unlock(@RequestBody UnlockDTO req) {
        return R.ok(noteAccessService.unlock(req.getTargetType(), req.getTargetId(), req.getPassword()));
    }

    /** 离开笔记/目录时撤销本次解锁 token，实现一次性访问 */
    @PostMapping("/revoke")
    public R<Void> revoke(@RequestBody List<String> tokens) {
        noteAccessService.revokeRawTokens(tokens);
        return R.ok();
    }

    @GetMapping("/crypto-key/status")
    public R<Map<String, Object>> cryptoKeyStatus() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("hasKey", cryptoKeyService.hasKey());
        return R.ok(data);
    }

    @PostMapping("/crypto-key")
    public R<Void> setCryptoKey(@RequestBody CryptoKeyDTO req) {
        cryptoKeyService.setOrRotate(req);
        return R.ok();
    }
}
