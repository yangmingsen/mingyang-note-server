package top.yms.note.service;

import top.yms.note.dto.UnlockResultVO;
import top.yms.note.entity.NoteEntity;

import java.util.List;

public interface NoteAccessService {
    /** 直接加密（不设密码）：标记 isLocked、加密正文、移出索引；密码在首次解锁时设置。 */
    void encrypt(String targetType, String targetId);

    void setPassword(String targetType, String targetId, String password);

    void cancelPassword(String targetType, String targetId, String password);

    UnlockResultVO unlock(String targetType, String targetId, String password);

    /** 撤销本次解锁签发的 token（离开笔记/目录时调用，实现一次性访问） */
    void revokeRawTokens(List<String> rawTokens);

    void requireUnlockForNote(NoteEntity note);

    void requireUnlockForFolder(String folderId);

    boolean isNoteLockedByTree(NoteEntity note);
}
