package top.yms.note.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import top.yms.note.service.OcrTextExtractor;
import top.yms.note.service.SysConfigService;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OCR 扩展点默认实现：按 ocr-client-api 的 HTTP 协议调用识别服务。
 *
 * <p>对应接口：</p>
 * <ul>
 *   <li>POST {base-url}/api/ocr/recognize-url，JSON {@code {"url":"..."}}</li>
 *   <li>POST {base-url}/api/ocr/recognize，multipart 字段名 image</li>
 * </ul>
 * <p>由 t_sys_config 的 ocr.enabled 控制；未开启或调用失败时返回 null，不影响笔记保存。</p>
 */
@Component
public class HttpOcrTextExtractor implements OcrTextExtractor {
    private static final Logger log = LoggerFactory.getLogger(HttpOcrTextExtractor.class);

    private final SysConfigService sysConfigService;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();

    public HttpOcrTextExtractor(SysConfigService sysConfigService, ObjectMapper objectMapper) {
        this.sysConfigService = sysConfigService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String recognizeUrl(String imageUrl) {
        if (!enabled() || imageUrl == null || imageUrl.isBlank()) return null;
        String absolute = absoluteUrl(imageUrl.trim());
        if (absolute == null) return null;
        try {
            Map<String, String> body = new LinkedHashMap<>();
            body.put("url", absolute);
            HttpHeaders headers = jsonHeaders();
            HttpEntity<Map<String, String>> entity = new HttpEntity<>(body, headers);
            String response = restTemplate.postForEntity(url("/api/ocr/recognize-url"), entity, String.class).getBody();
            return parseText(response);
        } catch (Exception e) {
            log.warn("OCR URL 识别失败，忽略：{}", imageUrl, e);
            return null;
        }
    }

    @Override
    public String recognizeBytes(byte[] imageBytes, String fileName) {
        if (!enabled() || imageBytes == null || imageBytes.length == 0) return null;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            String name = fileName == null || fileName.isBlank() ? "image.png" : fileName;
            ByteArrayResource resource = new ByteArrayResource(imageBytes) {
                @Override
                public String getFilename() {
                    return name;
                }
            };
            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("image", resource);
            HttpEntity<MultiValueMap<String, Object>> entity = new HttpEntity<>(body, headers);
            String response = restTemplate.postForEntity(url("/api/ocr/recognize"), entity, String.class).getBody();
            return parseText(response);
        } catch (Exception e) {
            log.warn("OCR 图片流识别失败，忽略：{}", fileName, e);
            return null;
        }
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
        String caller = config("ocr.caller", "mingyang-note");
        if (!caller.isBlank()) headers.set("X-Caller", caller);
        return headers;
    }

    private String parseText(String response) {
        if (response == null || response.isBlank()) return null;
        try {
            JsonNode root = objectMapper.readTree(response);
            if (root.path("code").asInt() != 200) return null;
            String text = root.path("data").path("text").asText("");
            return text.trim().isEmpty() ? null : text;
        } catch (Exception e) {
            log.warn("OCR 响应解析失败：{}", response, e);
            return null;
        }
    }

    private String absoluteUrl(String imageUrl) {
        if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) return imageUrl;
        String prefix = config("ocr.image-url-prefix", "http://127.0.0.1:8021");
        if (prefix.endsWith("/")) prefix = prefix.substring(0, prefix.length() - 1);
        if (imageUrl.startsWith("/")) return prefix + imageUrl;
        return null;
    }

    private String url(String path) {
        String base = config("ocr.base-url", "http://127.0.0.1:8010");
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base + path;
    }

    private boolean enabled() {
        return Boolean.parseBoolean(config("ocr.enabled", "false"));
    }

    private String config(String key, String defaultValue) {
        try {
            String value = sysConfigService.getConfigs().get(key);
            return value == null || value.isBlank() ? defaultValue : value.trim();
        } catch (Exception e) {
            return defaultValue;
        }
    }

    /** 保留给后续排查编码问题：multipart 边界使用 UTF-8 名称。 */
    @SuppressWarnings("unused")
    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
