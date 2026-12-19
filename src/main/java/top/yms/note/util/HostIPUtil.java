package top.yms.note.util;

import java.net.InetAddress;

/**
 * 获取本机 IP，用于跨域放行当前运行机器。
 * 参考 task-view 项目 top.yms.task.util.HostIPUtil。
 */
public class HostIPUtil {

    private HostIPUtil() {
    }

    /**
     * 返回本机 IP（InetAddress.getLocalHost 解析出的主机地址）。
     */
    public static String getLocalIP() {
        try {
            InetAddress ip = InetAddress.getLocalHost();
            return ip.getHostAddress();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
