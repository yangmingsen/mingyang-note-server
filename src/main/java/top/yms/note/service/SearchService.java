package top.yms.note.service;

import top.yms.note.dto.SearchResultVO;
import top.yms.note.entity.NoteEntity;

import java.util.List;

/** 全局搜索服务：负责 Lucene 索引维护与检索。 */
public interface SearchService {

    /** 新增或更新单篇笔记索引；内部吞掉异常，避免影响笔记主流程。 */
    void indexNote(NoteEntity note);

    /** 从索引中删除笔记（回收站/彻底删除）。 */
    void deleteNote(String noteId);

    /** 从数据库重建全部未删除笔记索引，返回成功索引篇数。 */
    int rebuildAll();

    /** 重新评估某目录及其子目录下所有笔记的索引状态（目录密码变更/目录移动后调用）。 */
    void reindexFolderTree(String userId, String folderId);

    /** 索引为空且配置允许时，启动时自动重建。 */
    void rebuildIfEmpty();

    /** 按当前登录用户检索，limit 会受系统参数上限约束。 */
    List<SearchResultVO> search(String keyword, int limit);
}
