package top.yms.note.controller;

import org.springframework.web.bind.annotation.*;
import top.yms.note.common.R;
import top.yms.note.entity.NoteEntity;
import top.yms.note.service.ShareService;

import java.util.Map;

@RestController
public class ShareController {

    private final ShareService shareService;

    public ShareController(ShareService shareService) {
        this.shareService = shareService;
    }

    @PostMapping("/api/notes/{id}/share")
    public R<Map<String, Object>> create(@PathVariable String id) {
        return R.ok(shareService.create(id));
    }

    @DeleteMapping("/api/notes/{id}/share")
    public R<Void> cancel(@PathVariable String id) {
        shareService.cancel(id);
        return R.ok();
    }

    @GetMapping("/api/share/{token}")
    public R<NoteEntity> getByToken(@PathVariable String token) {
        return R.ok(shareService.getByToken(token));
    }
}
