package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import top.yms.note.common.BusinessException;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteShareEntity;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.mapper.NoteShareMapper;
import top.yms.note.service.ShareService;
import top.yms.note.util.UserContext;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class ShareServiceImpl implements ShareService {

    private final NoteMapper noteMapper;
    private final NoteShareMapper shareMapper;

    public ShareServiceImpl(NoteMapper noteMapper, NoteShareMapper shareMapper) {
        this.noteMapper = noteMapper;
        this.shareMapper = shareMapper;
    }

    @Override
    public Map<String, Object> create(String noteId) {
        String userId = UserContext.getUserId();
        NoteEntity note = noteMapper.selectById(noteId);
        if (note == null || !userId.equals(note.getUserId()) || note.getIsDeleted() == 1) {
            throw new BusinessException(404, "笔记不存在");
        }
        NoteShareEntity share = shareMapper.selectOne(new LambdaQueryWrapper<NoteShareEntity>()
                .eq(NoteShareEntity::getNoteId, noteId)
                .eq(NoteShareEntity::getUserId, userId)
                .last("LIMIT 1"));
        if (share == null) {
            share = new NoteShareEntity();
            share.setNoteId(noteId);
            share.setUserId(userId);
            share.setToken(UUID.randomUUID().toString().replace("-", ""));
            share.setViewCount(0);
            shareMapper.insert(share);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", share.getToken());
        result.put("url", "/share/" + share.getToken());
        return result;
    }

    @Override
    public void cancel(String noteId) {
        String userId = UserContext.getUserId();
        shareMapper.delete(new LambdaQueryWrapper<NoteShareEntity>()
                .eq(NoteShareEntity::getNoteId, noteId)
                .eq(NoteShareEntity::getUserId, userId));
    }

    @Override
    public NoteEntity getByToken(String token) {
        NoteShareEntity share = shareMapper.selectOne(new LambdaQueryWrapper<NoteShareEntity>()
                .eq(NoteShareEntity::getToken, token)
                .last("LIMIT 1"));
        if (share == null) throw new BusinessException(404, "分享链接不存在或已取消");
        if (share.getExpireTime() != null && share.getExpireTime().before(new java.util.Date())) {
            throw new BusinessException(410, "分享链接已过期");
        }
        NoteEntity note = noteMapper.selectById(share.getNoteId());
        if (note == null || note.getIsDeleted() == 1) {
            throw new BusinessException(404, "笔记已被删除");
        }
        share.setViewCount((share.getViewCount() == null ? 0 : share.getViewCount()) + 1);
        shareMapper.updateById(share);
        return note;
    }
}
