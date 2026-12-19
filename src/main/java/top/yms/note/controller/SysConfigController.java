package top.yms.note.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.yms.note.common.R;
import top.yms.note.service.SysConfigService;

import java.util.Map;

/**
 * 系统参数接口：返回全部 key-value 配置。
 * 前端启动时拉取一次并缓存，供 PDF 预览大小上限等开关使用。
 */
@RestController
@RequestMapping("/api/configs")
public class SysConfigController {

    private final SysConfigService sysConfigService;

    public SysConfigController(SysConfigService sysConfigService) {
        this.sysConfigService = sysConfigService;
    }

    @GetMapping
    public R<Map<String, String>> get() {
        return R.ok(sysConfigService.getConfigs());
    }
}
