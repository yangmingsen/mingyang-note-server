package top.yms.note.controller;

import org.springframework.web.bind.annotation.*;
import top.yms.note.common.R;
import top.yms.note.entity.TagEntity;
import top.yms.note.service.TagService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tags")
public class TagController {

    private final TagService tagService;

    public TagController(TagService tagService) {
        this.tagService = tagService;
    }

    @GetMapping
    public R<List<TagEntity>> list() {
        return R.ok(tagService.list());
    }

    @PostMapping
    public R<TagEntity> create(@RequestBody Map<String, String> body) {
        return R.ok(tagService.create(body.get("name")));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        tagService.delete(id);
        return R.ok();
    }
}
