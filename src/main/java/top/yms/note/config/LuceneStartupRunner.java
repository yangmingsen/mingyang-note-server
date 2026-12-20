package top.yms.note.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import top.yms.note.service.SearchService;

/** 启动时若索引目录为空且配置允许，自动从数据库重建 Lucene 索引。 */
@Component
public class LuceneStartupRunner implements ApplicationRunner {
    private final SearchService searchService;

    public LuceneStartupRunner(SearchService searchService) {
        this.searchService = searchService;
    }

    @Override
    public void run(ApplicationArguments args) {
        searchService.rebuildIfEmpty();
    }
}
