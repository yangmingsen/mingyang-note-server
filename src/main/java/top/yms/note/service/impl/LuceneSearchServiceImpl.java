package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.cn.smart.SmartChineseAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.BoostQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.MatchNoDocsQuery;
import org.apache.lucene.search.PhraseQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import top.yms.note.dto.SearchResultVO;
import top.yms.note.entity.FolderEntity;
import top.yms.note.entity.NoteEntity;
import top.yms.note.mapper.FolderMapper;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.service.NoteTextExtractor;
import top.yms.note.service.SearchService;
import top.yms.note.service.SysConfigService;
import top.yms.note.util.UserContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Lucene 全局搜索实现。
 *
 * <p>索引按 userId 隔离，每个用户只能搜到自己的笔记；回收站笔记出库。
 * 正文由 {@link NoteTextExtractor} 按类型抽取，OCR/Tika 是否参与由系统参数控制。</p>
 */
@Service
public class LuceneSearchServiceImpl implements SearchService {
    private static final Logger log = LoggerFactory.getLogger(LuceneSearchServiceImpl.class);
    private static final String DEFAULT_INDEX_PATH = "D:\\TestEnv\\mingyang-note\\index";
    private static final String FIELD_NOTE_ID = "noteId";
    private static final String FIELD_USER_ID = "userId";
    private static final String FIELD_TITLE = "title";
    private static final String FIELD_SUMMARY = "summary";
    private static final String FIELD_CONTENT = "content";
    private static final String FIELD_NOTE_TYPE = "noteType";
    private static final String FIELD_FOLDER_ID = "folderId";
    private static final String FIELD_UPDATE_TIME = "updateTime";

    private final SysConfigService sysConfigService;
    private final NoteMapper noteMapper;
    private final FolderMapper folderMapper;
    private final NoteTextExtractor noteTextExtractor;

    public LuceneSearchServiceImpl(SysConfigService sysConfigService, NoteMapper noteMapper,
                                   FolderMapper folderMapper, NoteTextExtractor noteTextExtractor) {
        this.sysConfigService = sysConfigService;
        this.noteMapper = noteMapper;
        this.folderMapper = folderMapper;
        this.noteTextExtractor = noteTextExtractor;
    }

    @Override
    public void indexNote(NoteEntity note) {
        if (!enabled() || note == null || note.getId() == null) return;
        // 加密笔记、以及加密目录（含所有子目录）下的笔记不入索引；已存在的旧索引一并清除
        boolean needRemove = (note.getIsDeleted() != null && note.getIsDeleted() == 1)
                || isLockedByTree(note);
        try (Directory directory = FSDirectory.open(indexPath());
             Analyzer analyzer = new SmartChineseAnalyzer();
             IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(analyzer))) {
            if (needRemove) {
                writer.deleteDocuments(new Term(FIELD_NOTE_ID, note.getId()));
            } else {
                writer.updateDocument(new Term(FIELD_NOTE_ID, note.getId()), buildDocument(note));
            }
            writer.commit();
        } catch (Exception e) {
            log.warn("写入 Lucene 索引失败，忽略：noteId={}", note.getId(), e);
        }
    }

    @Override
    public void deleteNote(String noteId) {
        if (!enabled() || noteId == null || noteId.isBlank()) return;
        try (Directory directory = FSDirectory.open(indexPath());
             Analyzer analyzer = new SmartChineseAnalyzer();
             IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(analyzer))) {
            writer.deleteDocuments(new Term(FIELD_NOTE_ID, noteId));
            writer.commit();
        } catch (Exception e) {
            log.warn("删除 Lucene 索引失败，忽略：noteId={}", noteId, e);
        }
    }

    @Override
    public int rebuildAll() {
        int count = 0;
        try (Directory directory = FSDirectory.open(indexPath());
             Analyzer analyzer = new SmartChineseAnalyzer();
             IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(analyzer))) {
            writer.deleteAll();
            List<NoteEntity> notes = noteMapper.selectList(new LambdaQueryWrapper<NoteEntity>()
                    .eq(NoteEntity::getIsDeleted, 0));
            // 一次读出当前用户的目录树，避免逐篇查询数据库
            Map<String, Map<String, FolderEntity>> folderMapsByUser = new HashMap<>();
            int skipped = 0;
            for (NoteEntity note : notes) {
                try {
                    if (isLockedByTree(note, folderMapsByUser)) {
                        skipped++;
                        continue;
                    }
                    writer.updateDocument(new Term(FIELD_NOTE_ID, note.getId()), buildDocument(note));
                    count++;
                } catch (Exception e) {
                    log.warn("重建索引跳过笔记：noteId={}", note.getId(), e);
                }
            }
            writer.commit();
            log.info("Lucene 索引重建完成，成功 {} / {} 篇，加密跳过 {} 篇", count, notes.size(), skipped);
        } catch (Exception e) {
            log.error("重建 Lucene 索引失败", e);
        }
        return count;
    }

    @Override
    public void reindexFolderTree(String userId, String folderId) {
        if (!enabled() || userId == null || userId.isBlank() || folderId == null || folderId.isBlank()) return;
        Set<String> folderIds = collectFolderAndDescendants(userId, folderId);
        List<NoteEntity> notes = noteMapper.selectList(new LambdaQueryWrapper<NoteEntity>()
                .eq(NoteEntity::getUserId, userId)
                .in(NoteEntity::getFolderId, folderIds));
        Map<String, Map<String, FolderEntity>> folderMapsByUser = new HashMap<>();
        try (Directory directory = FSDirectory.open(indexPath());
             Analyzer analyzer = new SmartChineseAnalyzer();
             IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(analyzer))) {
            for (NoteEntity note : notes) {
                boolean needRemove = (note.getIsDeleted() != null && note.getIsDeleted() == 1)
                        || isLockedByTree(note, folderMapsByUser);
                if (needRemove) {
                    writer.deleteDocuments(new Term(FIELD_NOTE_ID, note.getId()));
                } else {
                    // 目录锁定时正文未被加密，这里读到的就是明文，可以直接入索引
                    writer.updateDocument(new Term(FIELD_NOTE_ID, note.getId()), buildDocument(note));
                }
            }
            writer.commit();
        } catch (Exception e) {
            log.warn("重建目录索引失败，忽略：folderId={}", folderId, e);
        }
    }

    @Override
    public void rebuildIfEmpty() {
        if (!enabled() || !Boolean.parseBoolean(config("lucene.rebuild-on-empty", "true"))) return;
        try (Directory directory = FSDirectory.open(indexPath())) {
            if (DirectoryReader.indexExists(directory)) {
                try (DirectoryReader reader = DirectoryReader.open(directory)) {
                    if (reader.numDocs() > 0) return;
                }
            }
            rebuildAll();
        } catch (Exception e) {
            log.warn("检查 Lucene 索引是否为空失败，跳过自动重建", e);
        }
    }

    @Override
    public List<SearchResultVO> search(String keyword, int limit) {
        if (!enabled() || keyword == null || keyword.isBlank()) return Collections.emptyList();
        String userId = UserContext.getUserId();
        if (userId == null || userId.isBlank()) return Collections.emptyList();

        int size = Math.max(1, Math.min(limit, intConfig("lucene.max-results", 50)));
        // 兜底：加密笔记、加密目录（含子目录）下的笔记即使仍留在旧索引里，也不能在全局搜索中泄露标题/片段
        Set<String> lockedNoteIds = hiddenNoteIds(userId);
        try (Directory directory = FSDirectory.open(indexPath());
             Analyzer analyzer = new SmartChineseAnalyzer()) {
            if (!DirectoryReader.indexExists(directory)) return Collections.emptyList();
            try (DirectoryReader reader = DirectoryReader.open(directory)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                Query textQuery = buildTextQuery(keyword.trim(), analyzer);
                BooleanQuery query = new BooleanQuery.Builder()
                        .add(textQuery, BooleanClause.Occur.MUST)
                        .add(new TermQuery(new Term(FIELD_USER_ID, userId)), BooleanClause.Occur.FILTER)
                        .build();
                TopDocs topDocs = searcher.search(query, size);
                List<SearchResultVO> results = new ArrayList<>();
                for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
                    Document doc = searcher.doc(scoreDoc.doc);
                    if (lockedNoteIds.contains(doc.get(FIELD_NOTE_ID))) continue;
                    results.add(toVO(doc, keyword.trim(), scoreDoc.score));
                }
                return results;
            }
        } catch (Exception e) {
            log.warn("Lucene 搜索失败", e);
            return Collections.emptyList();
        }
    }

    /**
     * 判断笔记是否加密：自身设置阅读密码，或所在目录（含任意祖先目录）设置阅读密码。
     */
    private boolean isLockedByTree(NoteEntity note) {
        if (note == null) return false;
        if (note.getIsLocked() != null && note.getIsLocked() == 1) return true;
        String userId = note.getUserId();
        String folderId = note.getFolderId();
        if (userId == null || userId.isBlank() || folderId == null || folderId.isBlank() || "0".equals(folderId)) {
            return false;
        }
        List<FolderEntity> folders = folderMapper.selectList(new LambdaQueryWrapper<FolderEntity>()
                .eq(FolderEntity::getUserId, userId));
        Map<String, FolderEntity> map = new HashMap<>();
        for (FolderEntity f : folders) map.put(f.getId(), f);
        return hasLockedAncestor(folderId, map);
    }

    /** 带缓存版本，供全量重建/目录重建使用。 */
    private boolean isLockedByTree(NoteEntity note, Map<String, Map<String, FolderEntity>> cache) {
        if (note == null) return false;
        if (note.getIsLocked() != null && note.getIsLocked() == 1) return true;
        String userId = note.getUserId();
        String folderId = note.getFolderId();
        if (userId == null || userId.isBlank() || folderId == null || folderId.isBlank() || "0".equals(folderId)) {
            return false;
        }
        Map<String, FolderEntity> map = cache.computeIfAbsent(userId, this::folderMap);
        return hasLockedAncestor(folderId, map);
    }

    private boolean hasLockedAncestor(String folderId, Map<String, FolderEntity> map) {
        Set<String> seen = new HashSet<>();
        String cur = folderId;
        while (cur != null && !"0".equals(cur) && seen.add(cur)) {
            FolderEntity f = map.get(cur);
            if (f == null) break;
            if (f.getIsLocked() != null && f.getIsLocked() == 1) return true;
            cur = f.getParentId();
        }
        return false;
    }

    private Map<String, FolderEntity> folderMap(String userId) {
        List<FolderEntity> folders = folderMapper.selectList(new LambdaQueryWrapper<FolderEntity>()
                .eq(FolderEntity::getUserId, userId));
        Map<String, FolderEntity> map = new HashMap<>();
        for (FolderEntity f : folders) map.put(f.getId(), f);
        return map;
    }

    /** 目录自身 + 所有后代目录 ID。 */
    private Set<String> collectFolderAndDescendants(String userId, String rootId) {
        List<FolderEntity> folders = folderMapper.selectList(new LambdaQueryWrapper<FolderEntity>()
                .eq(FolderEntity::getUserId, userId));
        Map<String, List<String>> children = new HashMap<>();
        for (FolderEntity f : folders) {
            children.computeIfAbsent(f.getParentId(), k -> new ArrayList<>()).add(f.getId());
        }
        Set<String> result = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(rootId);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            if (!result.add(cur)) continue;
            for (String child : children.getOrDefault(cur, Collections.emptyList())) queue.add(child);
        }
        return result;
    }

    /** 当前用户所有不应出现在搜索结果中的笔记 ID：自身加密 + 加密目录树下的笔记。 */
    private Set<String> hiddenNoteIds(String userId) {
        Set<String> result = new HashSet<>();
        List<NoteEntity> notes = noteMapper.selectList(new LambdaQueryWrapper<NoteEntity>()
                .eq(NoteEntity::getUserId, userId));
        Map<String, Map<String, FolderEntity>> cache = new HashMap<>();
        for (NoteEntity note : notes) {
            if (isLockedByTree(note, cache)) result.add(note.getId());
        }
        return result;
    }

    private Document buildDocument(NoteEntity note) {
        Document doc = new Document();
        add(doc, FIELD_NOTE_ID, note.getId(), true);
        add(doc, FIELD_USER_ID, note.getUserId(), true);
        add(doc, FIELD_TITLE, note.getTitle() == null ? "" : note.getTitle(), true);
        add(doc, FIELD_SUMMARY, note.getSummary() == null ? "" : note.getSummary(), true);
        add(doc, FIELD_CONTENT, noteTextExtractor.extract(note), true);
        add(doc, FIELD_NOTE_TYPE, note.getNoteType() == null ? "" : note.getNoteType(), true);
        add(doc, FIELD_FOLDER_ID, note.getFolderId() == null ? "" : note.getFolderId(), true);
        add(doc, FIELD_UPDATE_TIME, formatDate(note.getUpdateTime()), true);
        return doc;
    }

    private void add(Document doc, String name, String value, boolean stored) {
        Field.Store store = stored ? Field.Store.YES : Field.Store.NO;
        if (FIELD_TITLE.equals(name) || FIELD_SUMMARY.equals(name) || FIELD_CONTENT.equals(name)) {
            doc.add(new TextField(name, value == null ? "" : value, store));
        } else {
            doc.add(new StringField(name, value == null ? "" : value, store));
        }
    }

    /**
     * 手写一个“每个输入词都必须命中”的查询：
     * 先按分析器切词，再对每个词在 title/summary/content 三个字段取 OR 并加权；
     * 外层用 MUST 串联所有词，同时给连续出现的短语额外加权。
     * SmartChineseAnalyzer 会把“国际会议”切成词，再用 MUST 串联，避免只命中单个字就泛化。
     */
    private Query buildTextQuery(String keyword, Analyzer analyzer) throws IOException {
        List<String> terms = new ArrayList<>();
        try (TokenStream stream = analyzer.tokenStream(null, keyword)) {
            CharTermAttribute termAttr = stream.addAttribute(CharTermAttribute.class);
            stream.reset();
            while (stream.incrementToken()) {
                String term = termAttr.toString();
                if (!term.isBlank()) terms.add(term);
            }
            stream.end();
        }
        if (terms.isEmpty()) return new MatchNoDocsQuery();

        BooleanQuery.Builder outer = new BooleanQuery.Builder();
        for (String term : terms) {
            BooleanQuery.Builder perTerm = new BooleanQuery.Builder();
            perTerm.add(new BoostQuery(new TermQuery(new Term(FIELD_TITLE, term)), 3.0f), BooleanClause.Occur.SHOULD);
            perTerm.add(new BoostQuery(new TermQuery(new Term(FIELD_SUMMARY, term)), 2.0f), BooleanClause.Occur.SHOULD);
            perTerm.add(new BoostQuery(new TermQuery(new Term(FIELD_CONTENT, term)), 1.0f), BooleanClause.Occur.SHOULD);
            outer.add(perTerm.build(), BooleanClause.Occur.MUST);
        }
        if (terms.size() > 1) {
            PhraseQuery.Builder phrase = new PhraseQuery.Builder();
            for (String term : terms) phrase.add(new Term(FIELD_CONTENT, term));
            outer.add(new BoostQuery(phrase.build(), 5.0f), BooleanClause.Occur.SHOULD);
        }
        return outer.build();
    }

    private SearchResultVO toVO(Document doc, String keyword, float score) {
        SearchResultVO vo = new SearchResultVO();
        vo.setNoteId(doc.get(FIELD_NOTE_ID));
        vo.setTitle(doc.get(FIELD_TITLE));
        vo.setHighlightTitle(highlight(doc.get(FIELD_TITLE), keyword, 200));
        String content = doc.get(FIELD_CONTENT);
        String snippetSource = content == null || content.isBlank() ? doc.get(FIELD_SUMMARY) : content;
        vo.setSnippet(highlight(snippetSource, keyword, 120));
        vo.setNoteType(doc.get(FIELD_NOTE_TYPE));
        vo.setFolderId(doc.get(FIELD_FOLDER_ID));
        vo.setSummary(doc.get(FIELD_SUMMARY));
        vo.setScore(score);
        vo.setUpdateTime(parseDate(doc.get(FIELD_UPDATE_TIME)));
        return vo;
    }

    /** 生成安全的高亮片段：原文先转义，仅命中词用 mark 包裹。 */
    private String highlight(String text, String keyword, int fragmentSize) {
        if (text == null || text.isBlank()) return "";
        if (keyword == null || keyword.isBlank()) return escapeHtml(abbreviate(text, fragmentSize));
        String lowerText = text.toLowerCase(Locale.ROOT);
        String lowerKeyword = keyword.toLowerCase(Locale.ROOT);
        int idx = lowerText.indexOf(lowerKeyword);
        if (idx < 0) return escapeHtml(abbreviate(text, fragmentSize));

        int start = Math.max(0, idx - fragmentSize / 3);
        int end = Math.min(text.length(), start + fragmentSize);
        if (end < idx + keyword.length()) end = Math.min(text.length(), idx + keyword.length());
        String before = text.substring(start, idx);
        String match = text.substring(idx, idx + keyword.length());
        String after = text.substring(idx + keyword.length(), end);
        StringBuilder sb = new StringBuilder();
        if (start > 0) sb.append('…');
        sb.append(escapeHtml(before)).append("<mark>").append(escapeHtml(match)).append("</mark>")
                .append(escapeHtml(after));
        if (end < text.length()) sb.append('…');
        return sb.toString();
    }

    private String abbreviate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String formatDate(Date date) {
        if (date == null) return "";
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(date);
    }

    private Date parseDate(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).parse(text);
        } catch (ParseException e) {
            return null;
        }
    }

    private Path indexPath() throws IOException {
        Path path = Paths.get(config("lucene.index.path", DEFAULT_INDEX_PATH));
        Files.createDirectories(path);
        return path;
    }

    private boolean enabled() {
        return Boolean.parseBoolean(config("lucene.enabled", "true"));
    }

    private int intConfig(String key, int defaultValue) {
        try {
            return Math.max(1, Integer.parseInt(config(key, String.valueOf(defaultValue))));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private String config(String key, String defaultValue) {
        try {
            String value = sysConfigService.getConfigs().get(key);
            return value == null || value.isBlank() ? defaultValue : value.trim();
        } catch (Exception e) {
            return defaultValue;
        }
    }
}
