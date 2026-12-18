package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import top.yms.note.common.BusinessException;
import top.yms.note.dto.NoteDTO;
import top.yms.note.entity.FolderEntity;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteShareEntity;
import top.yms.note.entity.NoteTagEntity;
import top.yms.note.mapper.*;
import top.yms.note.service.FileService;
import top.yms.note.service.NoteService;
import top.yms.note.util.UserContext;
import top.yms.storage.entity.UploadResp;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class NoteServiceImpl implements NoteService {

    private static final String TYPE_RICH_TEXT = "rich_text";
    private static final String TYPE_MARKDOWN = "markdown";
    private static final String TYPE_FILE = "file";
    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;

    private final NoteMapper noteMapper;
    private final FolderMapper folderMapper;
    private final TagMapper tagMapper;
    private final NoteTagMapper noteTagMapper;
    private final NoteShareMapper noteShareMapper;
    private final FileService fileService;

    public NoteServiceImpl(NoteMapper noteMapper, FolderMapper folderMapper, TagMapper tagMapper,
                           NoteTagMapper noteTagMapper, NoteShareMapper noteShareMapper,
                           FileService fileService) {
        this.noteMapper = noteMapper;
        this.folderMapper = folderMapper;
        this.tagMapper = tagMapper;
        this.noteTagMapper = noteTagMapper;
        this.noteShareMapper = noteShareMapper;
        this.fileService = fileService;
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
        String noteType = normalizeType(req.getNoteType());
        if (TYPE_FILE.equals(noteType)) {
            throw new BusinessException("文件类型笔记请通过 POST /api/notes/file 上传创建");
        }
        NoteEntity note = new NoteEntity();
        note.setUserId(userId);
        note.setFolderId(folderId);
        note.setTitle(req.getTitle() == null || req.getTitle().isBlank() ? "无标题笔记" : req.getTitle().trim());
        note.setNoteType(noteType);
        note.setContent(req.getContent() == null ? "" : req.getContent());
        note.setSummary(req.getSummary() != null && !req.getSummary().isBlank()
                ? req.getSummary() : generateSummary(note.getContent(), noteType));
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
    public NoteEntity createFile(MultipartFile file, String folderId, String title) {
        String userId = UserContext.getUserId();
        String targetFolder = folderId == null || folderId.isBlank() ? "0" : folderId;
        validateFolder(userId, targetFolder);
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件不能为空");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BusinessException("文件大小不能超过 20MB");
        }
        String original = file.getOriginalFilename() == null ? "未命名文件" : file.getOriginalFilename();
        original = original.replace('\\', '/');
        original = original.substring(original.lastIndexOf('/') + 1);
        String noteId = UUID.randomUUID().toString().replace("-", "");
        UploadResp resp = fileService.upload(file, MAX_FILE_BYTES, null, FileService.BIZ_NOTE_FILE, noteId);
        try {
            NoteEntity note = new NoteEntity();
            note.setId(noteId);
            note.setUserId(userId);
            note.setFolderId(targetFolder);
            note.setNoteType(TYPE_FILE);
            note.setTitle(title != null && !title.isBlank() ? title.trim() : original);
            note.setContent(""); // 二进制内容不进 MySQL
            note.setFileId(resp.getFileId());
            note.setFileName(original);
            note.setFileSize(file.getSize());
            note.setFileType(file.getContentType());
            note.setSummary(fileSummary(original, file.getSize()));
            note.setStarred(0);
            note.setIsDeleted(0);
            noteMapper.insert(note);
            return get(note.getId());
        } catch (RuntimeException e) {
            try { fileService.delete(resp.getFileId()); } catch (Exception ignored) { }
            throw e;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NoteEntity update(String id, NoteDTO.SaveRequest req) {
        String userId = UserContext.getUserId();
        NoteEntity note = ownedNote(id, userId);
        // 文件笔记替换附件时，旧文件不再被引用，记录与文件服务器同步清理
        String oldFileId = null;
        if (req.getFileId() != null && !req.getFileId().isBlank()
                && !req.getFileId().equals(note.getFileId()) && TYPE_FILE.equals(note.getNoteType())) {
            oldFileId = note.getFileId();
        }
        if (req.getTitle() != null) {
            note.setTitle(req.getTitle().isBlank() ? "无标题笔记" : req.getTitle().trim());
        }
        if (req.getNoteType() != null) {
            String noteType = normalizeType(req.getNoteType());
            if (TYPE_FILE.equals(noteType) && !TYPE_FILE.equals(note.getNoteType())) {
                throw new BusinessException("文件类型笔记请通过 POST /api/notes/file 上传创建");
            }
            note.setNoteType(noteType);
        }
        if (req.getContent() != null) {
            note.setContent(req.getContent());
            if (req.getSummary() == null) {
                note.setSummary(generateSummary(req.getContent(), note.getNoteType()));
            }
        }
        if (req.getSummary() != null) {
            note.setSummary(req.getSummary());
        }
        if (req.getStarred() != null) {
            note.setStarred(req.getStarred() == 1 ? 1 : 0);
        }
        if (req.getFileId() != null) note.setFileId(req.getFileId());
        if (req.getFileName() != null) note.setFileName(req.getFileName());
        if (req.getFileSize() != null) note.setFileSize(req.getFileSize());
        if (req.getFileType() != null) note.setFileType(req.getFileType());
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
        if (oldFileId != null && !oldFileId.isBlank()) {
            fileService.delete(oldFileId);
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
        NoteEntity note = ownedNote(id, userId);
        noteTagMapper.deleteByNoteId(id);
        noteShareMapper.delete(new LambdaQueryWrapper<NoteShareEntity>()
                .eq(NoteShareEntity::getNoteId, id)
                .eq(NoteShareEntity::getUserId, userId));
        noteMapper.deleteById(id);
        // 文件类型笔记彻底删除时，同步清理文件服务器上的二进制文件
        if (TYPE_FILE.equals(note.getNoteType()) && note.getFileId() != null && !note.getFileId().isBlank()) {
            fileService.delete(note.getFileId());
        }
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

    private String normalizeType(String noteType) {
        if (noteType == null || noteType.isBlank()) return TYPE_RICH_TEXT;
        String type = noteType.trim().toLowerCase(Locale.ROOT);
        if (!TYPE_RICH_TEXT.equals(type) && !TYPE_MARKDOWN.equals(type) && !TYPE_FILE.equals(type)) {
            throw new BusinessException("不支持的笔记类型：" + noteType);
        }
        return type;
    }

    private void validateFolder(String userId, String folderId) {
        if ("0".equals(folderId)) return;
        FolderEntity folder = folderMapper.selectById(folderId);
        if (folder == null || !userId.equals(folder.getUserId())) {
            throw new BusinessException(404, "文件夹不存在");
        }
    }

    private String fileSummary(String fileName, long size) {
        return "文件 · " + fileName + " · " + formatSize(size);
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / 1024.0 / 1024.0);
    }

    private String generateSummary(String content, String noteType) {
        if (content == null || content.isBlank()) return "";
        String text;
        if (TYPE_MARKDOWN.equals(noteType)) {
            text = content.replaceAll("```[\\s\\S]*?```", " ")
                    .replaceAll("!?\\[([^]]*)\\]\\([^)]*\\)", "$1")
                    .replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "")
                    .replaceAll("[*_~`>|]", " ");
        } else {
            text = content.replaceAll("<[^>]+>", " ")
                    .replaceAll("&nbsp;", " ")
                    .replaceAll("&lt;", "<")
                    .replaceAll("&gt;", ">")
                    .replaceAll("&amp;", "&");
        }
        text = text.replaceAll("\\s+", " ").trim();
        return text.length() > 200 ? text.substring(0, 200) : text;
    }
}
