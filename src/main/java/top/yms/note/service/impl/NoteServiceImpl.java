package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.yms.note.common.BusinessException;
import top.yms.note.dto.NoteDTO;
import top.yms.note.entity.FolderEntity;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteShareEntity;
import top.yms.note.entity.NoteTagEntity;
import top.yms.note.mapper.*;
import top.yms.note.service.NoteService;
import top.yms.note.util.UserContext;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class NoteServiceImpl implements NoteService {

    private final NoteMapper noteMapper;
    private final FolderMapper folderMapper;
    private final TagMapper tagMapper;
    private final NoteTagMapper noteTagMapper;
    private final NoteShareMapper noteShareMapper;

    public NoteServiceImpl(NoteMapper noteMapper, FolderMapper folderMapper, TagMapper tagMapper,
                           NoteTagMapper noteTagMapper, NoteShareMapper noteShareMapper) {
        this.noteMapper = noteMapper;
        this.folderMapper = folderMapper;
        this.tagMapper = tagMapper;
        this.noteTagMapper = noteTagMapper;
        this.noteShareMapper = noteShareMapper;
    }

    @Override
    public List<NoteEntity> list(String view, String folderId, String tagId, String keyword) {
        String userId = UserContext.getUserId();
        boolean trash = "trash".equals(view);
        LambdaQueryWrapper<NoteEntity> q = new LambdaQueryWrapper<NoteEntity>()
                .eq(NoteEntity::getUserId, userId)
                .eq(NoteEntity::getIsDeleted, trash ? 1 : 0);

        if ("starred".equals(view)) {
            q.eq(NoteEntity::getStarred, 1);
        } else if (!trash && !"tag".equals(view) && !"shared".equals(view)
                && folderId != null && !folderId.isBlank()) {
            List<String> folderIds = descendantFolderIds(userId, folderId);
            q.in(NoteEntity::getFolderId, folderIds);
        }

        if ("tag".equals(view) || (tagId != null && !tagId.isBlank())) {
            List<String> noteIds = noteTagMapper.selectList(new LambdaQueryWrapper<NoteTagEntity>()
                            .in(NoteTagEntity::getTagId, Collections.singletonList(tagId)))
                    .stream().map(NoteTagEntity::getNoteId).toList();
            if (noteIds.isEmpty()) return Collections.emptyList();
            q.in(NoteEntity::getId, noteIds);
        }

        if ("shared".equals(view)) {
            List<String> noteIds = noteShareMapper.selectList(new LambdaQueryWrapper<NoteShareEntity>()
                            .eq(NoteShareEntity::getUserId, userId))
                    .stream().map(NoteShareEntity::getNoteId).toList();
            if (noteIds.isEmpty()) return Collections.emptyList();
            q.in(NoteEntity::getId, noteIds);
        }

        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(NoteEntity::getTitle, kw)
                    .or().like(NoteEntity::getSummary, kw)
                    .or().like(NoteEntity::getContent, kw));
        }

        if (trash) {
            q.orderByDesc(NoteEntity::getDeleteTime);
        } else {
            q.orderByDesc(NoteEntity::getUpdateTime);
        }

        List<NoteEntity> notes = noteMapper.selectList(q);
        for (NoteEntity note : notes) {
            note.setContent(null); // 列表只返回摘要
        }
        fillExtraInfo(userId, notes);
        return notes;
    }

    @Override
    public NoteEntity get(String id) {
        String userId = UserContext.getUserId();
        NoteEntity note = ownedNote(id, userId);
        fillExtraInfo(userId, Collections.singletonList(note));
        return note;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NoteEntity create(NoteDTO.SaveRequest req) {
        String userId = UserContext.getUserId();
        String folderId = req.getFolderId() == null || req.getFolderId().isBlank() ? "0" : req.getFolderId();
        if (!"0".equals(folderId)) {
            FolderEntity folder = folderMapper.selectById(folderId);
            if (folder == null || !userId.equals(folder.getUserId())) {
                throw new BusinessException(404, "文件夹不存在");
            }
        }
        NoteEntity note = new NoteEntity();
        note.setUserId(userId);
        note.setFolderId(folderId);
        note.setTitle(req.getTitle() == null || req.getTitle().isBlank() ? "无标题笔记" : req.getTitle().trim());
        note.setContent(req.getContent() == null ? "" : req.getContent());
        note.setSummary(req.getSummary() != null && !req.getSummary().isBlank()
                ? req.getSummary() : generateSummary(note.getContent()));
        note.setStarred(req.getStarred() != null && req.getStarred() == 1 ? 1 : 0);
        note.setIsDeleted(0);
        noteMapper.insert(note);
        if (req.getTagIds() != null) {
            setTags(note.getId(), req.getTagIds());
        }
        return get(note.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NoteEntity update(String id, NoteDTO.SaveRequest req) {
        String userId = UserContext.getUserId();
        NoteEntity note = ownedNote(id, userId);
        if (req.getTitle() != null) {
            note.setTitle(req.getTitle().isBlank() ? "无标题笔记" : req.getTitle().trim());
        }
        if (req.getContent() != null) {
            note.setContent(req.getContent());
            if (req.getSummary() == null) {
                note.setSummary(generateSummary(req.getContent()));
            }
        }
        if (req.getSummary() != null) {
            note.setSummary(req.getSummary());
        }
        if (req.getStarred() != null) {
            note.setStarred(req.getStarred() == 1 ? 1 : 0);
        }
        if (req.getFolderId() != null) {
            String folderId = req.getFolderId().isBlank() ? "0" : req.getFolderId();
            if (!"0".equals(folderId)) {
                FolderEntity folder = folderMapper.selectById(folderId);
                if (folder == null || !userId.equals(folder.getUserId())) {
                    throw new BusinessException(404, "文件夹不存在");
                }
            }
            note.setFolderId(folderId);
        }
        noteMapper.updateById(note);
        if (req.getTagIds() != null) {
            setTags(id, req.getTagIds());
        }
        return get(id);
    }

    @Override
    public void trash(String id) {
        NoteEntity note = ownedNote(id, UserContext.getUserId());
        note.setIsDeleted(1);
        note.setDeleteTime(new Date());
        noteMapper.updateById(note);
    }

    @Override
    public void restore(String id) {
        NoteEntity note = ownedNote(id, UserContext.getUserId());
        note.setIsDeleted(0);
        note.setDeleteTime(null);
        noteMapper.updateById(note);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePermanent(String id) {
        String userId = UserContext.getUserId();
        ownedNote(id, userId);
        noteTagMapper.deleteByNoteId(id);
        noteShareMapper.delete(new LambdaQueryWrapper<NoteShareEntity>()
                .eq(NoteShareEntity::getNoteId, id)
                .eq(NoteShareEntity::getUserId, userId));
        noteMapper.deleteById(id);
    }

    @Override
    public NoteEntity star(String id, Integer starred) {
        NoteEntity note = ownedNote(id, UserContext.getUserId());
        note.setStarred(starred != null && starred == 1 ? 1 : 0);
        noteMapper.updateById(note);
        return get(id);
    }

    @Override
    public NoteEntity move(String id, String folderId) {
        String userId = UserContext.getUserId();
        NoteEntity note = ownedNote(id, userId);
        String target = folderId == null || folderId.isBlank() ? "0" : folderId;
        if (!"0".equals(target)) {
            FolderEntity folder = folderMapper.selectById(target);
            if (folder == null || !userId.equals(folder.getUserId())) {
                throw new BusinessException(404, "目标文件夹不存在");
            }
        }
        note.setFolderId(target);
        noteMapper.updateById(note);
        return get(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setTags(String id, List<String> tagIds) {
        String userId = UserContext.getUserId();
        ownedNote(id, userId);
        noteTagMapper.deleteByNoteId(id);
        if (tagIds == null || tagIds.isEmpty()) return;
        for (String tagId : tagIds) {
            if (tagMapper.selectOne(new LambdaQueryWrapper<top.yms.note.entity.TagEntity>()
                    .eq(top.yms.note.entity.TagEntity::getId, tagId)
                    .eq(top.yms.note.entity.TagEntity::getUserId, userId)) == null) {
                continue;
            }
            NoteTagEntity rel = new NoteTagEntity();
            rel.setNoteId(id);
            rel.setTagId(tagId);
            noteTagMapper.insert(rel);
        }
    }

    private NoteEntity ownedNote(String id, String userId) {
        NoteEntity note = noteMapper.selectById(id);
        if (note == null || !userId.equals(note.getUserId())) {
            throw new BusinessException(404, "笔记不存在");
        }
        return note;
    }

    private List<String> descendantFolderIds(String userId, String rootId) {
        List<FolderEntity> all = folderMapper.selectList(new LambdaQueryWrapper<FolderEntity>()
                .eq(FolderEntity::getUserId, userId));
        List<String> ids = all.stream().map(FolderEntity::getId).toList();
        if ("0".equals(rootId) || rootId == null || rootId.isBlank()) {
            return ids;
        }
        if (!ids.contains(rootId)) {
            return Collections.singletonList(rootId);
        }
        Map<String, List<String>> childrenMap = new HashMap<>();
        for (FolderEntity f : all) {
            childrenMap.computeIfAbsent(f.getParentId(), k -> new ArrayList<>()).add(f.getId());
        }
        Set<String> result = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(rootId);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            result.add(cur);
            for (String child : childrenMap.getOrDefault(cur, Collections.emptyList())) {
                if (!result.contains(child)) queue.add(child);
            }
        }
        return new ArrayList<>(result);
    }

    private void fillExtraInfo(String userId, List<NoteEntity> notes) {
        if (notes.isEmpty()) return;
        List<String> noteIds = notes.stream().map(NoteEntity::getId).toList();
        Map<String, List<String>> tagMap = noteTagMapper.selectList(new LambdaQueryWrapper<NoteTagEntity>()
                        .in(NoteTagEntity::getNoteId, noteIds))
                .stream().collect(Collectors.groupingBy(NoteTagEntity::getNoteId,
                        Collectors.mapping(NoteTagEntity::getTagId, Collectors.toList())));
        Set<String> sharedIds = noteShareMapper.selectList(new LambdaQueryWrapper<NoteShareEntity>()
                        .eq(NoteShareEntity::getUserId, userId)
                        .in(NoteShareEntity::getNoteId, noteIds))
                .stream().map(NoteShareEntity::getNoteId).collect(Collectors.toSet());
        for (NoteEntity note : notes) {
            note.setTagIds(tagMap.getOrDefault(note.getId(), Collections.emptyList()));
            note.setShared(sharedIds.contains(note.getId()));
        }
    }

    private String generateSummary(String html) {
        if (html == null || html.isBlank()) return "";
        String text = html.replaceAll("<[^>]+>", " ")
                .replaceAll("&nbsp;", " ")
                .replaceAll("&lt;", "<")
                .replaceAll("&gt;", ">")
                .replaceAll("&amp;", "&")
                .replaceAll("\\s+", " ")
                .trim();
        return text.length() > 200 ? text.substring(0, 200) : text;
    }
}
