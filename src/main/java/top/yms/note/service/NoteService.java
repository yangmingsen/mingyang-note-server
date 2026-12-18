package top.yms.note.service;

import org.springframework.web.multipart.MultipartFile;
import top.yms.note.dto.NoteDTO;
import top.yms.note.entity.NoteEntity;

import java.util.List;

public interface NoteService {
    List<NoteEntity> list(String view, String folderId, String tagId, String keyword);
    NoteEntity get(String id);
    NoteEntity create(NoteDTO.SaveRequest req);
    /** 文件类型笔记：文件存文件服务器，MySQL 只保存 fileId 与元数据 */
    NoteEntity createFile(MultipartFile file, String folderId, String title);
    NoteEntity update(String id, NoteDTO.SaveRequest req);
    void trash(String id);
    void restore(String id);
    void deletePermanent(String id);
    NoteEntity star(String id, Integer starred);
    NoteEntity move(String id, String folderId);
    void setTags(String id, List<String> tagIds);
}
