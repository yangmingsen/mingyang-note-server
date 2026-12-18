package top.yms.note.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.yms.note.common.R;
import top.yms.note.dto.StateDTO;
import top.yms.note.service.StateService;

import java.util.Map;

/**
 * 用户 UI 状态快照接口（前端缓存优先，缺失时回源数据库）。
 */
@RestController
@RequestMapping("/api/state")
public class StateController {

    private final StateService stateService;

    public StateController(StateService stateService) {
        this.stateService = stateService;
    }

    @GetMapping
    public R<Map<String, Object>> get() {
        return R.ok(stateService.getState());
    }

    @PutMapping
    public R<Map<String, Object>> save(@RequestBody StateDTO.SaveRequest req) {
        return R.ok(stateService.saveState(req.getStateJson()));
    }
}
