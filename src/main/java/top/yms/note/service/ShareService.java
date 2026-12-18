package top.yms.note.service;

import top.yms.note.entity.NoteEntity;

import java.util.Map;

public interface ShareService {
    Map<String, Object> create(String noteId);
    void cancel(String noteId);
    NoteEntity getByToken(String token);
}
