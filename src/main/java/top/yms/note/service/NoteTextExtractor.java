package top.yms.note.service;

import top.yms.note.entity.NoteEntity;

/** 把任意类型笔记正文抽取成可索引的纯文本。 */
public interface NoteTextExtractor {
    String extract(NoteEntity note);
}
