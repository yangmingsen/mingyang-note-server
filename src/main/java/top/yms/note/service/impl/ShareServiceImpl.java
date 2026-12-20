package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import top.yms.note.common.BusinessException;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteShareEntity;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.mapper.NoteShareMapper;
import top.yms.note.service.ShareService;
import top.yms.note.service.SysConfigService;
import top.yms.note.util.HostIPUtil;
import top.yms.note.util.UserContext;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ShareServiceImpl implements ShareService {

    private final NoteMapper noteMapper;
    private final NoteShareMapper shareMapper;
    private final SysConfigService sysConfigService;

    /** 分享链接里前端/后端监听端口（从 yml 读，可用环境变量覆盖） */
    @Value("${share.frontend-port:5173}")
    private int frontendPort;
    @Value("${server.port:8021}")
    private int serverPort;

    public ShareServiceImpl(NoteMapper noteMapper, NoteShareMapper shareMapper, SysConfigService sysConfigService) {
        this.noteMapper = noteMapper;
        this.shareMapper = shareMapper;
        this.sysConfigService = sysConfigService;
    }

    @Override
    public Map<String, Object> create(String noteId) {
        String userId = UserContext.getUserId();
        NoteEntity note = noteMapper.selectById(noteId);
        if (note == null || !userId.equals(note.getUserId()) || note.getIsDeleted() == 1) {
            throw new BusinessException(404, "笔记不存在");
        }
        // 只分享"能在线显示"的笔记：富文本/Markdown，以及可预览的 file 类型；
        // 目录没有分享入口（本方法只接受笔记 id），zip/老 office 等不可预览二进制不允许分享。
        if (!isShareable(note)) {
            throw new BusinessException(400, "该类型笔记暂不支持分享");
        }
        NoteShareEntity share = shareMapper.selectOne(new LambdaQueryWrapper<NoteShareEntity>()
                .eq(NoteShareEntity::getNoteId, noteId)
                .eq(NoteShareEntity::getUserId, userId)
                .last("LIMIT 1"));
        if (share == null) {
            share = new NoteShareEntity();
            share.setNoteId(noteId);
            share.setUserId(userId);
            share.setToken(UUID.randomUUID().toString().replace("-", ""));
            share.setViewCount(0);
        }
        // 每次生成分享链接都把有效期重置为"现在 + share.expire-days 天"（默认 3 天，参数表可改）
        int days = expireDays();
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, days);
        share.setExpireTime(cal.getTime());
        if (share.getId() == null) shareMapper.insert(share);
        else shareMapper.updateById(share);

        // 生成局域网可直接访问的分享链接：本机 IP + 前端端口 + /share/{noteId}?{密文}
        // 把 token=..&api=.. 这段查询串整体做 base64url 编码（无 padding），
        // 链接里不再明文暴露 token / api，前端分享页自行解码还原（见 shareCodec.js）。
        String ip = HostIPUtil.getLocalIP();
        String apiHost = ip + ":" + serverPort;
        String plainQuery = "token=" + share.getToken() + "&api=" + apiHost;
        String encodedQuery = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(plainQuery.getBytes(StandardCharsets.UTF_8));
        String shareUrl = String.format("http://%s:%d/share/%s?%s",
                ip, frontendPort, noteId, encodedQuery);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", share.getToken());
        result.put("url", "/share/" + noteId + "?" + encodedQuery);
        result.put("shareUrl", shareUrl);
        result.put("apiHost", apiHost);
        result.put("expireDays", days);
        result.put("expireTime", share.getExpireTime());
        return result;
    }

    /** 分享有效期天数：优先 t_sys_config 的 share.expire-days，回退默认 3 */
    private int expireDays() {
        try {
            String raw = sysConfigService.getConfigs().get("share.expire-days");
            if (raw != null) {
                int n = Integer.parseInt(raw.trim());
                if (n > 0) return n;
            }
        } catch (Exception ignore) { /* 参数表不可用时回退默认值 */ }
        return 3;
    }

    /** 判断笔记是否可分享（与前端"能在线显示的才支持分享"一致） */
    private boolean isShareable(NoteEntity note) {
        String type = note.getNoteType();
        if (type == null) type = "rich_text";
        if ("rich_text".equals(type) || "markdown".equals(type) || "mindmap".equals(type) || "whiteboard".equals(type) || "sheet".equals(type)) return true;
        if (!"file".equals(type)) return false;
        String name = note.getFileName() != null ? note.getFileName() : note.getTitle();
        String ext = "";
        if (name != null && name.contains(".")) {
            ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        }
        // 图片 / PDF / 新版 Office（doc/ppt/xls 老格式不支持预览，故不可分享）/ 文本代码 / Markdown
        if (ext.matches("png|jpg|jpeg|gif|webp|bmp|svg|pdf|docx|xlsx|pptx|csv|md|markdown|txt|rtf|json|xml|html|css|js|ts|jsx|tsx|java|py|sql|sh|yaml|yml|log|ini|properties")) {
            return true;
        }
        return false;
    }

    @Override
    public void cancel(String noteId) {
        String userId = UserContext.getUserId();
        shareMapper.delete(new LambdaQueryWrapper<NoteShareEntity>()
                .eq(NoteShareEntity::getNoteId, noteId)
                .eq(NoteShareEntity::getUserId, userId));
    }

    @Override
    public NoteEntity getByToken(String token) {
        NoteShareEntity share = shareMapper.selectOne(new LambdaQueryWrapper<NoteShareEntity>()
                .eq(NoteShareEntity::getToken, token)
                .last("LIMIT 1"));
        if (share == null) throw new BusinessException(404, "分享链接不存在或已取消");
        if (share.getExpireTime() != null && share.getExpireTime().before(new java.util.Date())) {
            throw new BusinessException(410, "分享链接已过期");
        }
        NoteEntity note = noteMapper.selectById(share.getNoteId());
        if (note == null || note.getIsDeleted() == 1) {
            throw new BusinessException(404, "笔记已被删除");
        }
        share.setViewCount((share.getViewCount() == null ? 0 : share.getViewCount()) + 1);
        shareMapper.updateById(share);
        return note;
    }
}
