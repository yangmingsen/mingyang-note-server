package top.yms.note.service.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import top.yms.note.dto.TextPreviewVO;
import top.yms.note.entity.NoteEntity;
import top.yms.note.service.DocumentTextExtractor;
import top.yms.note.service.FileService;
import top.yms.note.service.NoteTextExtractor;
import top.yms.note.service.OcrTextExtractor;
import top.yms.note.service.SysConfigService;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 把各类型笔记正文抽取成纯文本供 Lucene 索引。
 *
 * <p>白板不抽取（只有图形，没有可索引文字）；其余类型按各自格式处理：</p>
 * <ul>
 *   <li>rich_text：去 HTML 标签，保留 img alt</li>
 *   <li>markdown：去 Markdown 标记，保留链接/图片 alt 与代码文字</li>
 *   <li>mindmap：抽 JSON 节点 text 字段</li>
 *   <li>sheet：抽 Univer 工作簿 JSON 的单元格 v 字段</li>
 *   <li>file：优先 Tika 服务，未开启时读取纯文本预览</li>
 * </ul>
 * <p>OCR/Tika 均由 t_sys_config 开关控制，默认关闭；失败只记录日志，不影响索引主流程。</p>
 */
@Component
public class NoteTextExtractorImpl implements NoteTextExtractor {
    private static final Logger log = LoggerFactory.getLogger(NoteTextExtractorImpl.class);

    private static final Pattern HTML_IMG = Pattern.compile("(?is)<img[^>]+src=[\"']([^\"']+)[\"']");
    private static final Pattern HTML_ALT = Pattern.compile("(?is)<img[^>]+alt=[\"']([^\"']*)[\"']");
    private static final Pattern MD_IMG = Pattern.compile("!\\[[^\\]]*\\]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)");
    private static final Pattern MINDMAP_TEXT = Pattern.compile("\"text\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern SHEET_VALUE = Pattern.compile("\"v\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final int MAX_OCR_IMAGES = 20;

    private final SysConfigService sysConfigService;
    private final FileService fileService;
    private final OcrTextExtractor ocrTextExtractor;
    private final DocumentTextExtractor documentTextExtractor;

    public NoteTextExtractorImpl(SysConfigService sysConfigService, FileService fileService,
                                 OcrTextExtractor ocrTextExtractor, DocumentTextExtractor documentTextExtractor) {
        this.sysConfigService = sysConfigService;
        this.fileService = fileService;
        this.ocrTextExtractor = ocrTextExtractor;
        this.documentTextExtractor = documentTextExtractor;
    }

    @Override
    public String extract(NoteEntity note) {
        if (note == null) return "";
        String type = note.getNoteType() == null || note.getNoteType().isBlank()
                ? "rich_text" : note.getNoteType().toLowerCase(Locale.ROOT);
        // 白板没有文字，不进正文索引（标题仍可搜索）
        if ("whiteboard".equals(type)) return "";

        String content = note.getContent() == null ? "" : note.getContent();
        StringBuilder sb = new StringBuilder();
        switch (type) {
            case "markdown" -> {
                sb.append(stripMarkdown(content));
                appendOcrText(content, sb);
            }
            case "rich_text" -> {
                sb.append(stripHtml(content));
                appendOcrText(content, sb);
            }
            case "mindmap" -> sb.append(extractJsonValues(content, MINDMAP_TEXT));
            case "sheet" -> sb.append(extractJsonValues(content, SHEET_VALUE));
            case "file" -> sb.append(extractFileText(note));
            default -> sb.append(stripHtml(content));
        }

        String text = normalize(sb.toString());
        int maxChars = intConfig("lucene.max-index-chars", 500000);
        return text.length() > maxChars ? text.substring(0, maxChars) : text;
    }

    private String stripHtml(String html) {
        if (html == null || html.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        Matcher alt = HTML_ALT.matcher(html);
        while (alt.find()) {
            String text = alt.group(1).trim();
            if (!text.isEmpty()) sb.append(text).append(' ');
        }
        String text = html.replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?is)<[^>]+>", " ");
        sb.append(decodeEntities(text));
        return normalize(sb.toString());
    }

    private String stripMarkdown(String markdown) {
        if (markdown == null || markdown.isBlank()) return "";
        String text = markdown
                // 保留代码内容，只去掉围栏标记
                .replaceAll("(?m)^\\s*```.*$", " ")
                // 链接/图片保留可读文字
                .replaceAll("!?\\[([^]]*)\\]\\([^)]*\\)", "$1")
                .replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "")
                .replaceAll("[*_~`>|]", " ");
        return normalize(decodeEntities(text));
    }

    private String extractJsonValues(String json, Pattern pattern) {
        if (json == null || json.isBlank()) return "";
        Matcher matcher = pattern.matcher(json);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String value = unescapeJson(matcher.group(1)).trim();
            if (!value.isEmpty()) sb.append(value).append(' ');
        }
        return normalize(sb.toString());
    }

    private String extractFileText(NoteEntity note) {
        String fileId = note.getFileId();
        if (fileId == null || fileId.isBlank()) return "";

        // 开启 Tika 时，docx/xlsx/pdf 等二进制文件走文档解析服务
        String tikaText = documentTextExtractor.extractByStorageFileId(fileId);
        if (tikaText != null && !tikaText.isBlank()) return normalize(tikaText);

        // 未开启或解析失败时，退回现有纯文本预览（txt/md/code 等）
        try {
            TextPreviewVO preview = fileService.readTextPreview(fileId, note.getFileName());
            if (preview != null && preview.isText() && preview.getContent() != null) {
                return normalize(preview.getContent());
            }
        } catch (Exception e) {
            log.warn("读取文件文本预览失败，忽略：fileId={}", fileId, e);
        }
        return "";
    }

    private void appendOcrText(String content, StringBuilder target) {
        if (!Boolean.parseBoolean(config("ocr.enabled", "false"))) return;
        Set<String> seen = new LinkedHashSet<>();
        Matcher htmlImg = HTML_IMG.matcher(content == null ? "" : content);
        while (htmlImg.find()) seen.add(decodeEntities(htmlImg.group(1).trim()));
        Matcher mdImg = MD_IMG.matcher(content == null ? "" : content);
        while (mdImg.find()) seen.add(decodeEntities(mdImg.group(1).trim()));

        int count = 0;
        for (String image : seen) {
            if (image.isEmpty() || count >= MAX_OCR_IMAGES) continue;
            count++;
            String text;
            if (image.startsWith("data:image")) {
                byte[] bytes = decodeDataImage(image);
                text = bytes == null ? null : ocrTextExtractor.recognizeBytes(bytes, "image.png");
            } else {
                text = ocrTextExtractor.recognizeUrl(image);
            }
            if (text != null && !text.isBlank()) target.append(normalize(text)).append(' ');
        }
    }

    private byte[] decodeDataImage(String dataUrl) {
        int comma = dataUrl.indexOf(',');
        if (comma < 0) return null;
        try {
            return Base64.getDecoder().decode(dataUrl.substring(comma + 1));
        } catch (Exception e) {
            log.warn("base64 图片解码失败，忽略", e);
            return null;
        }
    }

    private String unescapeJson(String value) {
        return value.replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\n", "\n")
                .replace("\\r", "\r")
                .replace("\\t", "\t");
    }

    private String decodeEntities(String text) {
        if (text == null) return "";
        return text.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'");
    }

    private String normalize(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    private boolean enabledOcr() {
        return Boolean.parseBoolean(config("ocr.enabled", "false"));
    }

    private int intConfig(String key, int defaultValue) {
        try {
            String value = config(key, String.valueOf(defaultValue));
            return Math.max(1, Integer.parseInt(value));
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
