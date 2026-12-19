package top.yms.note.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import top.yms.note.util.HostIPUtil;

import java.util.Arrays;

/**
 * 全局跨域配置。
 * 参考 task-view 项目 GlobalCorsConfig：host + port 笛卡尔积组合出允许的 origin，
 * 并在 getAllowedHosts() 中追加当前运行机器 IP，实现本机 IP 跨域放行。
 * 只需在 yaml 配置 cors.allowed-hosts / cors.allowed-ports / cors.allowed-method 即可维护。
 */
@Configuration
public class GlobalCorsConfig {
    private static final Logger logger = LoggerFactory.getLogger(GlobalCorsConfig.class);

    @Value("${cors.allowed-hosts}")
    private String allowedHosts;

    @Value("${cors.allowed-ports}")
    private String allowedPorts;

    @Value("${cors.allowed-method}")
    private String allowedMethod;

    private static final String SP = ",";

    /**
     * 在配置声明的 host 之外，追加当前运行机器 IP，实现本机 IP 跨域放行。
     * 参考 task-view GlobalCorsConfig#getAllowedHosts。
     */
    private String getAllowedHosts() {
        String hosts = this.allowedHosts;
        String localIP = HostIPUtil.getLocalIP();
        hosts = hosts + "," + localIP;
        return hosts;
    }

    /**
     * 组装 host+port 的笛卡尔积，生成允许的 origin 列表：
     * 先加入每个 host 的无端口形式 http://host，再加入 http://host:port 的全部组合。
     */
    private String[] getAllowedOrigins(String allowedHosts, String allowedPorts) {
        String[] hosts = getArray(allowedHosts);
        String[] ports = getArray(allowedPorts);
        int len = hosts.length;

        int totalSize = len + len * ports.length;
        String[] res = new String[totalSize];
        int idx = 0;
        for (String s : hosts) {
            res[idx++] = "http://" + s;
        }
        for (String host : hosts) {
            for (String port : ports) {
                res[idx] = "http://" + host + ":" + port;
                idx++;
            }
        }

        logger.info("AllowedOrigins => {}", Arrays.toString(res));
        return res;
    }

    private String[] getArray(String str) {
        return str.split(SP);
    }

    @Bean
    public CorsFilter corsFilter() {
        // 1. 添加 CORS 配置信息
        CorsConfiguration config = new CorsConfiguration();
        // 允许的域（host+port 笛卡尔积，含本机 IP）
        for (String origin : getAllowedOrigins(getAllowedHosts(), allowedPorts)) {
            config.addAllowedOrigin(origin);
        }

        // 是否发送 Cookie
        config.setAllowCredentials(true);

        // 允许的请求方式
        for (String method : getArray(allowedMethod)) {
            config.addAllowedMethod(method);
        }

        // 允许的头信息
        config.addAllowedHeader("*");

        // 暴露给前端的响应头（兼容原有行为）
        config.addExposedHeader("Authorization");

        // 预检结果缓存时间
        config.setMaxAge(3600L);

        // 2. 添加映射路径，拦截一切请求
        UrlBasedCorsConfigurationSource configSource = new UrlBasedCorsConfigurationSource();
        configSource.registerCorsConfiguration("/**", config);

        // 3. 返回新的 CorsFilter
        return new CorsFilter(configSource);
    }
}
