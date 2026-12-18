package top.yms.note.controller;

import org.springframework.web.bind.annotation.*;
import top.yms.note.common.R;
import top.yms.note.dto.FolderDTO;
import top.yms.note.entity.FolderEntity;
import top.yms.note.service.FolderService;

import java.util.List;

@RestController
@RequestMapping("/api/folders")
public class FolderController {

    private final FolderService folderService;

    public FolderController(FolderService folderService) {
        this.folderService = folderService;
    }

    @GetMapping("/tree")
    public R<List<FolderEntity>> tree() {
        return R.ok(folderService.tree());
    }

    @PostMapping
    public R<FolderEntity> create(@RequestBody FolderDTO.SaveRequest req) {
        return R.ok(folderService.create(req));
    }

    @PutMapping("/{id}")
    public R<FolderEntity> update(@PathVariable String id, @RequestBody FolderDTO.SaveRequest req) {
        return R.ok(folderService.update(id, req));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        folderService.delete(id);
        return R.ok();
    }
}
