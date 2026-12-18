package top.yms.note.service;

import java.util.Map;

public interface StateService {

    /**
     * 读取当前用户的 UI 状态快照。
     *
     * @return 含 stateJson / updateTime 的映射；无记录时 stateJson 为 null
     */
    Map<String, Object> getState();

    /**
     * 保存当前用户的 UI 状态快照（upsert）。
     */
    Map<String, Object> saveState(String stateJson);
}
