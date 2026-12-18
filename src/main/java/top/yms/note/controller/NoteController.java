package top.yms.note.controller;

import org.springframework.web.bind.annotation.*;
import top.yms.note.common.R;
import top.yms.note.dto.NoteDTO;
import top.yms.note.entity.NoteEntity;
import top.yms.note.service.NoteService;

import java.util.List;

@RestController
@RequestMapping("/api/notes")
public class NoteController {

    private final NoteService noteService;

    public NoteController(NoteService noteService) {
        this.noteService = noteService;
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
