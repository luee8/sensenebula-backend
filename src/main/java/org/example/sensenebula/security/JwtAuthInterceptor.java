package org.example.sensenebula.security;

import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.SysUser;
import org.example.sensenebula.repository.SysUserRepository;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Arrays;

/**
 * JWT 认证与角色校验拦截器。
 *
 * <p>处理顺序：取 token -> 解析 -> 校验用户状态 -> 写入请求属性 -> 检查 @RequireRole。
 * 对浏览器页面里的 &lt;img&gt; 无法设置 Authorization 的场景，也支持通过 ?token= 传递 token。</p>
 */
@Component
public class JwtAuthInterceptor implements HandlerInterceptor {

    private final JwtService jwtService;
    private final SysUserRepository userRepository;

    public JwtAuthInterceptor(JwtService jwtService, SysUserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // CORS 预检请求直接放行。
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = resolveToken(request);
        if (!StringUtils.hasText(token)) {
            throw new BusinessException(401, "未登录或缺少 Authorization: Bearer token");
        }

        Long userId = jwtService.getUserId(token);
        SysUser user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(401, "用户不存在或登录已失效"));
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(401, "用户已被停用");
        }
        if (user.getRole() == null || user.getRole().getStatus() == null || user.getRole().getStatus() != 1) {
            throw new BusinessException(403, "用户角色不可用");
        }

        request.setAttribute(AuthAttributes.CURRENT_USER, user);
        request.setAttribute(AuthAttributes.CURRENT_TOKEN, token);

        // 角色校验：方法级注解优先，其次类级注解。
        if (handler instanceof HandlerMethod) {
            HandlerMethod handlerMethod = (HandlerMethod) handler;
            RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
            if (requireRole == null) {
                requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
            }
            if (requireRole != null) {
                String current = user.getRole().getRoleCode();
                boolean allowed = Arrays.asList(requireRole.value()).contains(current);
                if (!allowed) {
                    throw new BusinessException(403, "无权限访问该接口，需要角色：" + Arrays.toString(requireRole.value()));
                }
            }
        }
        return true;
    }

    private String resolveToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            return authorization.substring(7).trim();
        }
        // 仅图片代理接口兼容 ?token=xxx；其它接口只接受 Authorization 请求头，
        // 避免 JWT 出现在 URL、浏览器历史、代理日志或 Referer 中。
        if ("GET".equalsIgnoreCase(request.getMethod()) && isImageProxyPath(request.getRequestURI())) {
            String token = request.getParameter("token");
            return StringUtils.hasText(token) ? token.trim() : null;
        }
        return null;
    }

    private boolean isImageProxyPath(String uri) {
        return uri != null
                && (uri.matches("^/api/face/captures/\\d+/image/?$")
                || uri.matches("^/api/persons/\\d+/photo/?$"));
    }
}
