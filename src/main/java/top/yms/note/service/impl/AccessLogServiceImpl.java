package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import top.yms.note.entity.AccessLogEntity;
import top.yms.note.mapper.AccessLogMapper;
import top.yms.note.service.AccessLogService;
import top.yms.note.util.UserContext;

import java.util.Date;

@Service
public class AccessLogServiceImpl implements AccessLogService {
    private final AccessLogMapper accessLogMapper;

    public AccessLogServiceImpl(AccessLogMapper accessLogMapper) {
        this.accessLogMapper = accessLogMapper;
    }

    @Override
    public void log(String action, String targetType, String targetId, boolean success, String detail) {
        AccessLogEntity log = new AccessLogEntity();
        log.setId(IdWorker.getIdStr());
        log.setUserId(UserContext.getUserId());
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setSuccess(success ? 1 : 0);
        log.setDetail(detail == null || detail.length() <= 255 ? detail : detail.substring(0, 255));
        log.setCreateTime(new Date());

        HttpServletRequest request = currentRequest();
        if (request != null) {
            log.setIp(request.getRemoteAddr());
            String ua = request.getHeader("User-Agent");
            log.setUserAgent(ua == null || ua.length() <= 255 ? ua : ua.substring(0, 255));
        }
        accessLogMapper.insert(log);
    }

    private HttpServletRequest currentRequest() {
        var attrs = RequestContextHolder.getRequestAttributes();
        return attrs instanceof ServletRequestAttributes sra ? sra.getRequest() : null;
    }
}
