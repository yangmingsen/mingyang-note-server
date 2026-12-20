package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.yms.note.common.BusinessException;
import top.yms.note.dto.FolderDTO;
import top.yms.note.entity.FolderEntity;
import top.yms.note.entity.NoteEntity;
import top.yms.note.mapper.FolderMapper;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.service.FolderService;
import top.yms.note.service.SearchService;
import top.yms.note.util.UserContext;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class FolderServiceImpl implements FolderService {

    private final FolderMapper folderMapper;
    private final NoteMapper noteMapper;
    private final SearchService searchService;

    public FolderServiceImpl(FolderMapper folderMapper, NoteMapper noteMapper, SearchService searchService) {
        this.folderMapper = folderMapper;
        this.noteMapper = noteMapper;
        this.searchService = searchService;
    }

    @Override
    public List<FolderEntity> tree() {
        String userId = UserContext.getUserId();
        List<FolderEntity> folders = folderMapper.selectList(new LambdaQueryWrapper<FolderEntity>()
                .eq(FolderEntity::getUserId, userId)
                .orderByAsc(FolderEntity::getSortOrder)
                .orderByAsc(FolderEntity::getCreateTime));

        Map<String, Long> countMap = noteMapper.selectList(new LambdaQueryWrapper<NoteEntity>()
                        .eq(NoteEntity::getUserId, userId)
                        .eq(NoteEntity::getIsDeleted, 0)
                        .select(NoteEntity::getFolderId))
                .stream()
                .collect(Collectors.groupingBy(NoteEntity::getFolderId, Collectors.counting()));

        Map<String, FolderEntity> nodeMap = new LinkedHashMap<>();
        for (FolderEntity f : folders) {
            f.setChildren(new ArrayList<>());
            f.setNoteCount(countMap.getOrDefault(f.getId(), 0L).intValue());
            nodeMap.put(f.getId(), f);
        }

        List<FolderEntity> roots = new ArrayList<>();
        for (FolderEntity f : folders) {
            FolderEntity parent = nodeMap.get(f.getParentId());
            if (parent != null && !Objects.equals(parent.getId(), f.getId())) {
                parent.getChildren().add(f);
            } else {
                roots.add(f);
            }
        }
        return roots;
    }

    @Override
    public FolderEntity create(FolderDTO.SaveRequest req) {
        String userId = UserContext.getUserId();
        String name = req.getName() == null ? "" : req.getName().trim();
        if (name.isEmpty()) {
            throw new BusinessException("文件夹名称不能为空");
        }
        String parentId = req.getParentId() == null || req.getParentId().isBlank() ? "0" : req.getParentId();
        if (!"0".equals(parentId)) {
            FolderEntity parent = folderMapper.selectById(parentId);
            if (parent == null || !userId.equals(parent.getUserId())) {
                throw new BusinessException(404, "父文件夹不存在");
            }
        }
        FolderEntity folder = new FolderEntity();
        folder.setUserId(userId);
        folder.setParentId(parentId);
        folder.setName(name);
        folder.setSortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder());
        folderMapper.insert(folder);
        return folder;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FolderEntity update(String id, FolderDTO.SaveRequest req) {
        String userId = UserContext.getUserId();
        FolderEntity folder = ownedFolder(id, userId);
        boolean parentChanged = false;
        if (req.getName() != null && !req.getName().isBlank()) {
            folder.setName(req.getName().trim());
        }
        if (req.getParentId() != null) {
            String parentId = req.getParentId().isBlank() ? "0" : req.getParentId();
            if (!"0".equals(parentId)) {
                FolderEntity parent = folderMapper.selectById(parentId);
                if (parent == null || !userId.equals(parent.getUserId())) {
                    throw new BusinessException(404, "目标父文件夹不存在");
                }
                // 禁止移动到自身或后代
                Set<String> descendants = collectDescendants(userId, id);
                if (descendants.contains(parentId)) {
                    throw new BusinessException("不能将文件夹移动到自己的子文件夹下");
                }
            }
            parentChanged = !Objects.equals(folder.getParentId(), parentId);
            folder.setParentId(parentId);
        }
        if (req.getSortOrder() != null) {
            folder.setSortOrder(req.getSortOrder());
        }
        folderMapper.updateById(folder);
        // 目录移动会改变继承的加密状态，重新评估该目录及所有后代笔记的索引
        if (parentChanged) {
            searchService.reindexFolderTree(userId, id);
        }
        return folder;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        String userId = UserContext.getUserId();
        ownedFolder(id, userId);
        Set<String> ids = collectDescendants(userId, id);
        ids.add(id);

        // 将文件夹下的笔记移入回收站
        List<NoteEntity> notes = noteMapper.selectList(new LambdaQueryWrapper<NoteEntity>()
                .eq(NoteEntity::getUserId, userId)
                .in(NoteEntity::getFolderId, ids)
                .eq(NoteEntity::getIsDeleted, 0));
        Date now = new Date();
        for (NoteEntity note : notes) {
            note.setIsDeleted(1);
            note.setDeleteTime(now);
            noteMapper.updateById(note);
        }
        folderMapper.deleteBatchIds(ids);
    }

    private FolderEntity ownedFolder(String id, String userId) {
        FolderEntity folder = folderMapper.selectById(id);
        if (folder == null || !userId.equals(folder.getUserId())) {
            throw new BusinessException(404, "文件夹不存在");
        }
        return folder;
    }

    private Set<String> collectDescendants(String userId, String rootId) {
        List<FolderEntity> all = folderMapper.selectList(new LambdaQueryWrapper<FolderEntity>()
                .eq(FolderEntity::getUserId, userId));
        Map<String, List<String>> childrenMap = new HashMap<>();
        for (FolderEntity f : all) {
            childrenMap.computeIfAbsent(f.getParentId(), k -> new ArrayList<>()).add(f.getId());
        }
        Set<String> result = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(rootId);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            for (String child : childrenMap.getOrDefault(cur, Collections.emptyList())) {
                if (result.add(child)) {
                    queue.add(child);
                }
            }
        }
        return result;
    }
}
