package top.yms.note.service;

public interface AccessLogService {
    void log(String action, String targetType, String targetId, boolean success, String detail);
}
