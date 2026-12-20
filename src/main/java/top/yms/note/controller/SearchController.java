package top.yms.note.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.yms.note.common.R;
import top.yms.note.dto.SearchResultVO;
import top.yms.note.service.SearchService;

import java.util.List;

/** 全局搜索接口：按当前登录用户检索自己的全部笔记。 */
@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    public R<List<SearchResultVO>> search(@RequestParam("q") String keyword,
                                          @RequestParam(value = "limit", required = false, defaultValue = "50") int limit) {
        return R.ok(searchService.search(keyword, limit));
    }

    /** 手动重建索引：返回成功索引的笔记篇数。 */
    @PostMapping("/rebuild")
    public R<Integer> rebuild() {
        return R.ok(searchService.rebuildAll());
    }
}
