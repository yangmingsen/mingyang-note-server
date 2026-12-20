package top.yms.note.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import top.yms.note.common.BusinessException;
import top.yms.note.common.R;
import top.yms.note.dto.TextPreviewVO;
import top.yms.note.entity.FileResourceEntity;
import top.yms.note.entity.NoteEntity;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.service.FileService;
import top.yms.note.service.NoteAccessService;
import top.yms.storage.entity.FileMetaVo;
import top.yms.storage.entity.UploadResp;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通用文件存储接口（图片/附件复用）。
 * 上传返回 fileId；访问走 /api/files/{fileId} 由文件服务器取流。
 */
@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileService fileService;
    private final NoteMapper noteMapper;
    private final NoteAccessService noteAccessService;

    public FileController(FileService fileService, NoteMapper noteMapper, NoteAccessService noteAccessService) {
        this.fileService = fileService;
        this.noteMapper = noteMapper;
        this.noteAccessService = noteAccessService;
    }

    /**
     * 通用文件上传（登录后可调用）。返回 fileId / downloadUrl / viewUrl。
     */
    @PostMapping("/upload")
    public R<Map<String, Object>> upload(@RequestParam("file") MultipartFile file,
                                         @RequestParam(value = "bizType", required = false) String bizType,
                                         @RequestParam(value = "bizId", required = false) String bizId) {
        UploadResp resp = fileService.upload(file, bizType, bizId);
        return R.ok(toMap(resp));
    }

    /**
     * 查询当前用户上传的文件资源记录（便于核对 fileId 与业务归属）。
     */
    @GetMapping("/resources")
    public R<List<FileResourceEntity>> resources(@RequestParam(value = "bizType", required = false) String bizType,
                                                 @RequestParam(value = "status", required = false) Integer status) {
        return R.ok(fileService.listResources(bizType, status));
    }

    /**
     * 读取文件文本预览（用于 file 类型笔记的内容展示）。
     * 预设文本扩展名或 Tika 检测为文本时返回正文与语言标识；二进制返回 isText=false。
     */
    @GetMapping("/{fileId}/text")
    public R<TextPreviewVO> text(@PathVariable String fileId,
                                 @RequestParam(value = "name", required = false) String name) {
        requireFileAccess(fileId);
        return R.ok(fileService.readTextPreview(fileId, name));
    }

    /**
     * 按 fileId 在线访问文件（图片直接内联显示）。
     * fileId 为随机 UUID，不可枚举；加入拦截器白名单以支持 <img src> 直接加载。
     */
    @GetMapping("/{fileId}")
    public void stream(@PathVariable String fileId, HttpServletResponse response) {
        requireFileAccess(fileId);
        FileMetaVo meta = fileService.getMeta(fileId);
        String type = (meta != null && meta.getType() != null && !meta.getType().isBlank())
                ? meta.getType() : "application/octet-stream";
        response.setContentType(type);
        // 图片类内联；其余类型作为下载
        if (type.startsWith("image/")) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, "public, max-age=86400");
        } else {
            String name = (meta != null && meta.getName() != null) ? meta.getName() : fileId;
            String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded);
        }
        try (InputStream in = fileService.getStream(fileId); OutputStream out = response.getOutputStream()) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) != -1) {
                out.write(buf, 0, len);
            }
            out.flush();
        } catch (Exception e) {
            throw new BusinessException("文件访问失败：" + e.getMessage());
        }
    }

    /**
     * 删除文件（登录后可调用）。
     */
    @DeleteMapping("/{fileId}")
    public R<Void> delete(@PathVariable String fileId) {
        fileService.delete(fileId);
        return R.ok();
    }

    /** 文件笔记二进制不做 AES 加密，只做阅读密码门禁；非笔记文件（头像/背景/正文图片）直接放行 */
    private void requireFileAccess(String fileId) {
        NoteEntity note = noteMapper.selectOne(new LambdaQueryWrapper<NoteEntity>()
                .eq(NoteEntity::getFileId, fileId)
                .last("LIMIT 1"));
        if (note != null) noteAccessService.requireUnlockForNote(note);
    }

    private Map<String, Object> toMap(UploadResp resp) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", resp.getFileId());
        m.put("downloadUrl", resp.getDownloadUrl());
        m.put("viewUrl", resp.getViewUrl());
        m.put("accessUrl", "/api/files/" + resp.getFileId());
        return m;
    }
}
