package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.yms.note.common.BusinessException;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteVersionEntity;
import top.yms.note.mapper.NoteVersionMapper;
import top.yms.note.service.CryptoKeyService;
import top.yms.note.service.NoteVersionService;

import java.util.List;
import java.util.Objects;

@Service
public class NoteVersionServiceImpl implements NoteVersionService {

    /** 每篇笔记最多保留的版本数，超出后清理最早的版本 */
    private static final int MAX_VERSIONS_PER_NOTE = 100;

    private final NoteVersionMapper noteVersionMapper;
    private final CryptoKeyService cryptoKeyService;

    public NoteVersionServiceImpl(NoteVersionMapper noteVersionMapper, CryptoKeyService cryptoKeyService) {
        this.noteVersionMapper = noteVersionMapper;
        this.cryptoKeyService = cryptoKeyService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void record(NoteEntity note) {
        if (note == null || note.getId() == null) return;
        // 文件类笔记的二进制在文件服务器，正文不在 MySQL，不产生版本
        if ("file".equals(note.getNoteType())) return;

        NoteVersionEntity latest = noteVersionMapper.selectOne(new LambdaQueryWrapper<NoteVersionEntity>()
                .eq(NoteVersionEntity::getNoteId, note.getId())
                .orderByDesc(NoteVersionEntity::getId)
                .last("LIMIT 1"));

        // 正文没变化不产生新版本（标题、星标、标签等元数据保存不记版本）
        if (latest != null && Objects.equals(latest.getContent(), note.getContent())) return;

        NoteVersionEntity version = new NoteVersionEntity();
        version.setNoteId(note.getId());
        version.setUserId(note.getUserId());
        version.setVersionNo(latest == null || latest.getVersionNo() == null ? 1 : latest.getVersionNo() + 1);
        version.setTitle(note.getTitle());
        version.setNoteType(note.getNoteType());
        version.setContent(note.getContent());
        version.setSummary(note.getSummary());
        noteVersionMapper.insert(version);

        prune(note.getId());
    }

    /** 超出保留上限时删除最早的版本，避免版本表无限增长 */
    private void prune(String noteId) {
        List<NoteVersionEntity> versions = noteVersionMapper.selectList(new LambdaQueryWrapper<NoteVersionEntity>()
                .select(NoteVersionEntity::getId)
                .eq(NoteVersionEntity::getNoteId, noteId)
                .orderByDesc(NoteVersionEntity::getId));
        if (versions.size() <= MAX_VERSIONS_PER_NOTE) return;
        List<String> keepIds = versions.subList(0, MAX_VERSIONS_PER_NOTE).stream()
                .map(NoteVersionEntity::getId).toList();
        noteVersionMapper.delete(new LambdaQueryWrapper<NoteVersionEntity>()
                .eq(NoteVersionEntity::getNoteId, noteId)
                .notIn(NoteVersionEntity::getId, keepIds));
    }

    @Override
    public List<NoteVersionEntity> list(String noteId) {
        return noteVersionMapper.selectList(new LambdaQueryWrapper<NoteVersionEntity>()
                .select(NoteVersionEntity::getId, NoteVersionEntity::getNoteId, NoteVersionEntity::getUserId,
                        NoteVersionEntity::getVersionNo, NoteVersionEntity::getTitle, NoteVersionEntity::getNoteType,
                        NoteVersionEntity::getSummary, NoteVersionEntity::getCreateTime)
                .eq(NoteVersionEntity::getNoteId, noteId)
                .orderByDesc(NoteVersionEntity::getVersionNo));
    }

    @Override
    public NoteVersionEntity get(String noteId, String versionId) {
        NoteVersionEntity version = noteVersionMapper.selectOne(new LambdaQueryWrapper<NoteVersionEntity>()
                .eq(NoteVersionEntity::getId, versionId)
                .eq(NoteVersionEntity::getNoteId, noteId));
        if (version == null) throw new BusinessException(404, "版本不存在");
        cryptoKeyService.decryptVersion(version);
        return version;
    }

    @Override
    public void deleteByNoteId(String noteId) {
        noteVersionMapper.delete(new LambdaQueryWrapper<NoteVersionEntity>()
                .eq(NoteVersionEntity::getNoteId, noteId));
    }
}
