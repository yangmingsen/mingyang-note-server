package top.yms.note.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import top.yms.note.service.DocumentTextExtractor;
import top.yms.note.service.SysConfigService;

/** 文档文本抽取扩展点默认实现：调用 Tika 服务 /api/extractor/text-by-storage-file-id。 */
@Component
public class HttpDocumentTextExtractor implements DocumentTextExtractor {
    private static final Logger log = LoggerFactory.getLogger(HttpDocumentTextExtractor.class);

    private final SysConfigService sysConfigService;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();

    public HttpDocumentTextExtractor(SysConfigService sysConfigService, ObjectMapper objectMapper) {
        this.sysConfigService = sysConfigService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String extractByStorageFileId(String storageFileId) {
        if (!enabled() || storageFileId == null || storageFileId.isBlank()) return null;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
            body.add("fileId", storageFileId);
            HttpEntity<MultiValueMap<String, String>> entity = new HttpEntity<>(body, headers);
            String response = restTemplate.postForEntity(endpoint(), entity, String.class).getBody();
            if (response == null || response.isBlank()) return null;
            JsonNode root = objectMapper.readTree(response);
            if (root.path("code").asInt() != 200) return null;
            String text = root.path("data").asText("");
            return text.trim().isEmpty() ? null : text;
        } catch (Exception e) {
            log.warn("Tika 文档解析失败，忽略：fileId={}", storageFileId, e);
            return null;
        }
    }

    private String endpoint() {
        String base = config("tika.request-parse-url", "http://127.0.0.1:8011/");
        if (!base.endsWith("/")) base = base + "/";
        return base + "api/extractor/text-by-storage-file-id";
    }

    private boolean enabled() {
        return Boolean.parseBoolean(config("tika.enabled", "false"));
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
