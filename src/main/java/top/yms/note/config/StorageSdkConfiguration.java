package top.yms.note.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import top.yms.storage.client.config.StorageClientAutoConfiguration;

/**
 * 手动导入 storage-sdk 的自动配置。
 *
 * <p>storage-sdk 1.0.2 是基于 Spring Boot 2 编译的，只通过
 * {@code META-INF/spring.factories} 注册自动配置；Spring Boot 3 已移除该机制，
 * 因此默认不会被加载。这里用 {@link Import} 显式导入，Boot 3 就会正常创建 StorageClient bean。</p>
 *
 * <p>SDK 内部只用 HttpURLConnection + Jackson，无 javax.servlet 依赖，Java 21 下运行无冲突。</p>
 */
@Configuration
@Import(StorageClientAutoConfiguration.class)
public class StorageSdkConfiguration {
}
