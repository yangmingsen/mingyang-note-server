package top.yms.note.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import top.yms.note.common.R;
import top.yms.note.dto.NoteDTO;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteVersionEntity;
import top.yms.note.service.NoteService;
import top.yms.note.service.NoteVersionService;

import java.util.List;

@RestController
@RequestMapping("/api/notes")
public class NoteController {

    private final NoteService noteService;
    private final NoteVersionService noteVersionService;

    public NoteController(NoteService noteService, NoteVersionService noteVersionService) {
        this.noteService = noteService;
        this.noteVersionService = noteVersionService;
    }

    @GetMapping
    public R<List<NoteEntity>> list(@RequestParam(required = false) String view,
                                    @RequestParam(required = false) String folderId,
                                    @RequestParam(required = false) String tagId,
                                    @RequestParam(required = false) String keyword) {
        return R.ok(noteService.list(view, folderId, tagId, keyword));
    }

    @GetMapping("/search")
    public R<List<NoteEntity>> search(@RequestParam String keyword) {
        return R.ok(noteService.list("latest", null, null, keyword));
    }

    @GetMapping("/{id}")
    public R<NoteEntity> get(@PathVariable String id) {
        return R.ok(noteService.get(id));
    }

    @PostMapping
    public R<NoteEntity> create(@RequestBody NoteDTO.SaveRequest req) {
        return R.ok(noteService.create(req));
    }

    /** 上传文件：Markdown 由后端解析为文本笔记存库；其余生成 file 类型笔记（二进制存文件服务器，MySQL 存元数据） */
    @PostMapping(value = "/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<NoteEntity> createFile(@RequestParam("file") MultipartFile file,
                                    @RequestParam(value = "folderId", required = false) String folderId,
                                    @RequestParam(value = "title", required = false) String title) {
        return R.ok(noteService.createFile(file, folderId, title));
    }

    @PutMapping("/{id}")
    public R<NoteEntity> update(@PathVariable String id, @RequestBody NoteDTO.SaveRequest req) {
        return R.ok(noteService.update(id, req));
    }

    @DeleteMapping("/{id}")
    public R<Void> trash(@PathVariable String id) {
        noteService.trash(id);
        return R.ok();
    }

    @PostMapping("/{id}/restore")
    public R<Void> restore(@PathVariable String id) {
        noteService.restore(id);
        return R.ok();
    }

    @DeleteMapping("/{id}/permanent")
    public R<Void> deletePermanent(@PathVariable String id) {
        noteService.deletePermanent(id);
        return R.ok();
    }

    /** 正文版本列表（不含正文）；file 类型笔记无版本 */
    @GetMapping("/{id}/versions")
    public R<List<NoteVersionEntity>> versions(@PathVariable String id) {
        noteService.get(id); // 校验笔记归属
        return R.ok(noteVersionService.list(id));
    }

    /** 单个版本详情（含当时的正文原文） */
    @GetMapping("/{id}/versions/{versionId}")
    public R<NoteVersionEntity> version(@PathVariable String id, @PathVariable String versionId) {
        noteService.get(id); // 校验笔记归属
        return R.ok(noteVersionService.get(id, versionId));
    }

    @PutMapping("/{id}/star")
    public R<NoteEntity> star(@PathVariable String id, @RequestBody NoteDTO.StarRequest req) {
        return R.ok(noteService.star(id, req.getStarred()));
    }

    @PutMapping("/{id}/move")
    public R<NoteEntity> move(@PathVariable String id, @RequestBody NoteDTO.MoveRequest req) {
        return R.ok(noteService.move(id, req.getFolderId()));
    }

    @PutMapping("/{id}/tags")
    public R<Void> setTags(@PathVariable String id, @RequestBody NoteDTO.TagsRequest req) {
        noteService.setTags(id, req.getTagIds());
        return R.ok();
    }
}
