package top.yms.note.interceptor;

import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import top.yms.note.util.JwtUtil;
import top.yms.note.util.UserContext;

/**
 * JWT 认证拦截器
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    public AuthInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        String path = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())
                || path.startsWith("/api/auth/login")
                || path.startsWith("/api/auth/register")
                || path.startsWith("/api/share/")
                // 系统参数：非敏感配置（如 PDF 预览大小上限），分享页未登录也需要读取
                || path.equals("/api/configs")
                // 文件流访问：<img>/<a> 标签不会携带 Authorization 头，
                // fileId 为随机 UUID 不可枚举，故仅放行 GET /api/files/{fileId}；
                // /api/files/resources 是登录用户的资源记录查询，不能放行。
                || (path.startsWith("/api/files/") && !path.equals("/api/files/resources")
                    && "GET".equalsIgnoreCase(request.getMethod()))) {
            // 文件流保持匿名可访问（头像/图片 <img> 不带 Authorization），
            // 但如果前端携带了 JWT，这里顺手解析用户身份，供加密文件笔记做归属校验。
            String fileAuth = request.getHeader("Authorization");
            if (fileAuth == null || fileAuth.isBlank()) fileAuth = request.getParameter("token");
            String fileToken = (fileAuth != null && fileAuth.startsWith("Bearer "))
                    ? fileAuth.substring(7).trim() : fileAuth;
            if (fileToken != null && !fileToken.isBlank() && jwtUtil.validateToken(fileToken)) {
                Claims claims = jwtUtil.parseToken(fileToken);
                Object userId = claims.get("userId");
                if (userId != null) UserContext.setUserId(String.valueOf(userId));
            }
            return true;
        }

        String auth = request.getHeader("Authorization");
        if (auth == null || auth.isBlank()) {
            auth = request.getParameter("token");
        }
        String token = (auth != null && auth.startsWith("Bearer ")) ? auth.substring(7).trim() : auth;
        if (token == null || token.isBlank() || !jwtUtil.validateToken(token)) {
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":401,\"msg\":\"未登录或登录已过期\"}");
            return false;
        }

        Claims claims = jwtUtil.parseToken(token);
        Object userId = claims.get("userId");
        if (userId == null) {
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":401,\"msg\":\"无效的身份凭证\"}");
            return false;
        }
        UserContext.setUserId(String.valueOf(userId));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }
}
