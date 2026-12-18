package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.yms.note.common.BusinessException;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteTagEntity;
import top.yms.note.entity.TagEntity;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.mapper.NoteTagMapper;
import top.yms.note.mapper.TagMapper;
import top.yms.note.service.TagService;
import top.yms.note.util.UserContext;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class TagServiceImpl implements TagService {

    private final TagMapper tagMapper;
    private final NoteTagMapper noteTagMapper;
    private final NoteMapper noteMapper;

    public TagServiceImpl(TagMapper tagMapper, NoteTagMapper noteTagMapper, NoteMapper noteMapper) {
        this.tagMapper = tagMapper;
        this.noteTagMapper = noteTagMapper;
        this.noteMapper = noteMapper;
    }

    @Override
    public List<TagEntity> list() {
        String userId = UserContext.getUserId();
        List<TagEntity> tags = tagMapper.selectList(new LambdaQueryWrapper<TagEntity>()
                .eq(TagEntity::getUserId, userId)
                .orderByAsc(TagEntity::getCreateTime));
        List<String> validNoteIds = noteMapper.selectList(new LambdaQueryWrapper<NoteEntity>()
                        .eq(NoteEntity::getUserId, userId)
                        .eq(NoteEntity::getIsDeleted, 0)
                        .select(NoteEntity::getId))
                .stream().map(NoteEntity::getId).toList();
        Map<String, Long> counts = noteTagMapper.selectList(new LambdaQueryWrapper<NoteTagEntity>()
                        .in(NoteTagEntity::getNoteId, validNoteIds.isEmpty() ? List.of("__none__") : validNoteIds))
                .stream().collect(Collectors.groupingBy(NoteTagEntity::getTagId, Collectors.counting()));
        for (TagEntity tag : tags) {
            tag.setNoteCount(counts.getOrDefault(tag.getId(), 0L).intValue());
        }
        return tags;
    }

    @Override
    public TagEntity create(String rawName) {
        String userId = UserContext.getUserId();
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) throw new BusinessException("标签名不能为空");
        Long exists = tagMapper.selectCount(new LambdaQueryWrapper<TagEntity>()
                .eq(TagEntity::getUserId, userId).eq(TagEntity::getName, name));
        if (exists != null && exists > 0) throw new BusinessException(409, "标签已存在");
        TagEntity tag = new TagEntity();
        tag.setUserId(userId);
        tag.setName(name);
        tagMapper.insert(tag);
        tag.setNoteCount(0);
        return tag;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        String userId = UserContext.getUserId();
        TagEntity tag = tagMapper.selectById(id);
        if (tag == null || !userId.equals(tag.getUserId())) {
            throw new BusinessException(404, "标签不存在");
        }
        noteTagMapper.deleteByTagId(id);
        tagMapper.deleteById(id);
    }
}
