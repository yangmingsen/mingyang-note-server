package top.yms.note.service;

import java.util.Map;

public interface SysConfigService {
    /** 返回全部系统参数（config_key -> config_value） */
    Map<String, String> getConfigs();
}
