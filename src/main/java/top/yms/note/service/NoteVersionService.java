package top.yms.note.service;

import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteVersionEntity;

import java.util.List;

/** 笔记正文版本：t_note 每次新增/更新正文时新增一条记录 */
public interface NoteVersionService {
    /** 为文本类笔记记录一个正文版本；内容与最新版本相同则跳过 */
    void record(NoteEntity note);

    /** 某笔记的版本列表（不含正文） */
    List<NoteVersionEntity> list(String noteId);

    /** 某笔记的指定版本（含正文） */
    NoteVersionEntity get(String noteId, String versionId);

    /** 彻底删除笔记时清理其版本 */
    void deleteByNoteId(String noteId);
}
