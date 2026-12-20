package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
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
import top.yms.note.service.CryptoKeyService;
import top.yms.note.service.FileService;
import top.yms.note.service.NoteAccessService;
import top.yms.note.service.NoteService;
import top.yms.note.service.NoteVersionService;
import top.yms.note.service.SearchService;
import top.yms.note.util.UserContext;
import top.yms.storage.entity.UploadResp;

import java.nio.ByteBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class NoteServiceImpl implements NoteService {

    private static final String TYPE_RICH_TEXT = "rich_text";
    private static final String TYPE_MARKDOWN = "markdown";
    private static final String TYPE_MINDMAP = "mindmap";
    private static final String TYPE_WHITEBOARD = "whiteboard";
    private static final String TYPE_SHEET = "sheet";
    private static final String TYPE_FILE = "file";
    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private static final List<String> MARKDOWN_EXTENSIONS = List.of(".md", ".markdown", ".mdown", ".mkd");
    private static final Pattern MD_HEADING = Pattern.compile("(?m)^#{1,6}\\s+\\S");
    private static final Pattern MD_LIST = Pattern.compile("(?m)^\\s*[-*+]\\s+\\S");
    private static final Pattern MD_QUOTE = Pattern.compile("(?m)^\\s*>\\s+\\S");
    private static final Pattern MD_LINK = Pattern.compile("\\[[^\\]]+\\]\\([^)]+\\)");
    private static final Pattern MD_EMPHASIS = Pattern.compile("\\*\\*[^*]+\\*\\*|__[^_]+__");
    private static final Pattern MM_TEXT = Pattern.compile("\"text\"\\s*:\\s*\"([^\"]*)\"");
    // Univer 工作簿 JSON 的单元格值形如 "v":"文本" 或 "v":123
    private static final Pattern SHEET_CELL_TEXT = Pattern.compile("\"v\"\\s*:\\s*\"([^\"]*)\"");

    private final NoteMapper noteMapper;
    private final FolderMapper folderMapper;
    private final TagMapper tagMapper;
    private final NoteTagMapper noteTagMapper;
    private final NoteShareMapper noteShareMapper;
    private final FileService fileService;
    private final NoteVersionService noteVersionService;
    private final SearchService searchService;
    private final CryptoKeyService cryptoKeyService;
    private final NoteAccessService noteAccessService;

    public NoteServiceImpl(NoteMapper noteMapper, FolderMapper folderMapper, TagMapper tagMapper,
                           NoteTagMapper noteTagMapper, NoteShareMapper noteShareMapper,
                           FileService fileService, NoteVersionService noteVersionService,
                           SearchService searchService, CryptoKeyService cryptoKeyService,
                           NoteAccessService noteAccessService) {
        this.noteMapper = noteMapper;
        this.folderMapper = folderMapper;
        this.tagMapper = tagMapper;
        this.noteTagMapper = noteTagMapper;
        this.noteShareMapper = noteShareMapper;
        this.fileService = fileService;
        this.noteVersionService = noteVersionService;
        this.searchService = searchService;
        this.cryptoKeyService = cryptoKeyService;
        this.noteAccessService = noteAccessService;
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
            noteAccessService.requireUnlockForFolder(folderId);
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
            boolean locked = noteAccessService.isNoteLockedByTree(note);
            note.setLocked(locked);
            if (locked) note.setSummary(null); // 锁定笔记不在列表泄露摘要
        }
        fillExtraInfo(userId, notes);
        return notes;
    }

    @Override
    public NoteEntity get(String id) {
        String userId = UserContext.getUserId();
        NoteEntity note = ownedNote(id, userId);
        noteAccessService.requireUnlockForNote(note);
        cryptoKeyService.decryptFields(note);
        note.setLocked(noteAccessService.isNoteLockedByTree(note));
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
        // 初始版本：与页面新建/Markdown 上传对齐，后续每次正文变化再新增版本
        noteVersionService.record(note);
        searchService.indexNote(note);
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
        noteAccessService.requireUnlockForFolder(targetFolder);
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件不能为空");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BusinessException("文件大小不能超过 20MB");
        }
        String original = file.getOriginalFilename() == null ? "未命名文件" : file.getOriginalFilename();
        original = original.replace('\\', '/');
        original = original.substring(original.lastIndexOf('/') + 1);

        // Markdown 在后端识别并解析为文本笔记：正文入库，不上传文件服务器、不产生资源记录。
        // 前端只需统一走本接口，无需自己判断扩展名或读取文件内容。
        if (isMarkdownUpload(file, original)) {
            NoteDTO.SaveRequest req = new NoteDTO.SaveRequest();
            req.setTitle(title != null && !title.isBlank() ? title.trim() : stripMarkdownExtension(original));
            req.setNoteType(TYPE_MARKDOWN);
            req.setContent(readMarkdownContent(file));
            req.setFolderId(targetFolder);
            return create(req);
        }

        // 用 MP 内置雪花算法生成 id（需先拿到 id 作为上传 bizId），与 @TableId 默认策略一致
        String noteId = IdWorker.getIdStr();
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
            searchService.indexNote(note);
            return get(note.getId());
        } catch (RuntimeException e) {
            try { fileService.delete(resp.getFileId()); } catch (Exception ignored) { }
            throw e;
        }
    }

    /** 扩展名 / MIME 明确为 Markdown，或 UTF-8 文本中同时出现两种以上典型 Markdown 语法，则按 Markdown 处理 */
    private boolean isMarkdownUpload(MultipartFile file, String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (MARKDOWN_EXTENSIONS.stream().anyMatch(lower::endsWith)) return true;
        String contentType = file.getContentType();
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("markdown")) return true;
        String text = decodeUtf8OrNull(file);
        if (text == null || text.isBlank()) return false;
        int signals = 0;
        if (MD_HEADING.matcher(text).find()) signals++;
        if (text.contains("```") || text.contains("~~~")) signals++;
        if (MD_LIST.matcher(text).find()) signals++;
        if (MD_QUOTE.matcher(text).find()) signals++;
        if (MD_LINK.matcher(text).find()) signals++;
        if (MD_EMPHASIS.matcher(text).find()) signals++;
        return signals >= 2;
    }

    private String readMarkdownContent(MultipartFile file) {
        String text = decodeUtf8OrNull(file);
        if (text == null) throw new BusinessException("Markdown 文件必须是 UTF-8 编码的文本");
        return text;
    }

    /** 严格 UTF-8 解码，避免把二进制误当文本；同时去掉 BOM */
    private String decodeUtf8OrNull(MultipartFile file) {
        try {
            CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            String text = decoder.decode(ByteBuffer.wrap(file.getBytes())).toString();
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (Exception e) {
            return null;
        }
    }

    private String stripMarkdownExtension(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        for (String ext : MARKDOWN_EXTENSIONS) {
            if (lower.endsWith(ext)) return filename.substring(0, filename.length() - ext.length());
        }
        return filename;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NoteEntity update(String id, NoteDTO.SaveRequest req) {
        String userId = UserContext.getUserId();
        NoteEntity note = ownedNote(id, userId);
        noteAccessService.requireUnlockForNote(note);
        cryptoKeyService.decryptFields(note); // 先还原明文，再应用前端提交和重建索引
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
        // 索引必须用明文；之后再加密落库，版本表保存的也是密文
        searchService.indexNote(note);
        cryptoKeyService.encryptFields(note);
        noteMapper.updateById(note);
        // 正文存 MySQL 的笔记每次保存新增一条版本；服务内部会跳过正文未变化的保存及 file 类型
        noteVersionService.record(note);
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
        searchService.deleteNote(id);
    }

    @Override
    public void restore(String id) {
        NoteEntity note = ownedNote(id, UserContext.getUserId());
        note.setIsDeleted(0);
        note.setDeleteTime(null);
        noteMapper.updateById(note);
        cryptoKeyService.decryptFields(note); // 索引使用明文，数据库仍保留密文
        searchService.indexNote(note);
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
        noteVersionService.deleteByNoteId(id);
        noteMapper.deleteById(id);
        searchService.deleteNote(id);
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
        // 移动会改变继承的加密状态：移入加密目录则移除索引，移出则重建索引
        searchService.indexNote(note);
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
        if (!TYPE_RICH_TEXT.equals(type) && !TYPE_MARKDOWN.equals(type)
                && !TYPE_MINDMAP.equals(type) && !TYPE_WHITEBOARD.equals(type)
                && !TYPE_SHEET.equals(type) && !TYPE_FILE.equals(type)) {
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
        if (TYPE_MINDMAP.equals(noteType) || TYPE_WHITEBOARD.equals(noteType)) {
            // 脑图/白板正文是 JSON（脑图节点 text、白板 text 元素），抽取前几个文本作为列表摘要，避免展示整段 JSON
            var matcher = MM_TEXT.matcher(content);
            List<String> topics = new ArrayList<>();
            while (matcher.find() && topics.size() < 5) {
                String topic = matcher.group(1).trim();
                if (!topic.isEmpty()) topics.add(topic);
            }
            return String.join(" · ", topics);
        }
        if (TYPE_SHEET.equals(noteType)) {
            // 表格正文是 Univer 工作簿 JSON，抽取前几个单元格文本作为列表摘要
            var matcher = SHEET_CELL_TEXT.matcher(content);
            List<String> values = new ArrayList<>();
            while (matcher.find() && values.size() < 5) {
                String value = matcher.group(1).trim();
                if (!value.isEmpty()) values.add(value);
            }
            return String.join(" · ", values);
        }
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
