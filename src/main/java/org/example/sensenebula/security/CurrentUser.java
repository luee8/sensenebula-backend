package org.example.sensenebula.security;

import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.SysUser;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;

/**
 * 当前登录用户读取工具。
 *
 * <p>JwtAuthInterceptor 会把登录用户放入请求属性；业务层/控制器通过本类读取，
 * 避免每个接口都手动解析 Authorization。</p>
 */
@Component
public class CurrentUser {

    /** 获取当前登录用户；定时任务/无请求上下文时返回 null。 */
    public SysUser getUserOrNull() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes)) {
            return null;
        }
        ServletRequestAttributes servletAttributes = (ServletRequestAttributes) attributes;
        HttpServletRequest request = servletAttributes.getRequest();
        Object value = request.getAttribute(AuthAttributes.CURRENT_USER);
        return value instanceof SysUser ? (SysUser) value : null;
    }

    /** 获取当前登录用户；不存在时抛出 401。 */
    public SysUser requireUser() {
        SysUser user = getUserOrNull();
        if (user == null) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return user;
    }

    public Long userId() {
        SysUser user = getUserOrNull();
        return user == null ? null : user.getUserId();
    }

    /** 当前请求携带的 JWT；定时任务或无请求上下文时返回 null。 */
    public String currentToken() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes)) {
            return null;
        }
        Object value = ((ServletRequestAttributes) attributes).getRequest()
                .getAttribute(AuthAttributes.CURRENT_TOKEN);
        return value instanceof String ? (String) value : null;
    }

    public String roleCode() {
        SysUser user = getUserOrNull();
        return user == null || user.getRole() == null ? null : user.getRole().getRoleCode();
    }
}
