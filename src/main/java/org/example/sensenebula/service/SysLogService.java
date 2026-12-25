package org.example.sensenebula.service;

import org.example.sensenebula.model.SysLog;
import org.example.sensenebula.repository.SysLogRepository;
import org.example.sensenebula.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;

/**
 * 系统操作日志服务。
 * 记录登录、查询、告警处置、人像库同步、导出和同步任务等操作，便于审计与排查。
 */
@Service
public class SysLogService {

    private static final Logger log = LoggerFactory.getLogger(SysLogService.class);

    private final SysLogRepository sysLogRepository;
    private final CurrentUser currentUser;

    public SysLogService(SysLogRepository sysLogRepository, CurrentUser currentUser) {
        this.sysLogRepository = sysLogRepository;
        this.currentUser = currentUser;
    }

    /** 记录当前请求用户的操作，请求上下文缺失时 user_id 为空。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String module, String operation, String detail, boolean success) {
        record(currentUser.userId(), module, operation, detail, success);
    }

    /** 记录指定用户的操作（例如登录成功/失败时用户可能尚未写入请求属性）。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long userId, String module, String operation, String detail, boolean success) {
        try {
            SysLog entity = new SysLog();
            entity.setUserId(userId);
            entity.setModule(limit(module, 50));
            entity.setOperation(limit(operation, 100));
            entity.setDetail(limit(detail, 1000));
            entity.setStatus(success ? 1 : 0);

            ServletRequestAttributes servletAttributes = currentServletRequest();
            if (servletAttributes != null) {
                HttpServletRequest request = servletAttributes.getRequest();
                entity.setMethod(request.getMethod());
                entity.setPath(limit(request.getRequestURI(), 200));
                entity.setIp(clientIp(request));
            }
            sysLogRepository.save(entity);
        } catch (Exception e) {
            // 日志失败不能影响主业务。
            log.warn("写入系统操作日志失败: {}", e.getMessage());
        }
    }

    private ServletRequestAttributes currentServletRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes ? (ServletRequestAttributes) attributes : null;
    }

    private String clientIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        // 只有本机反向代理（如 Vite/本机 Nginx）才信任 X-Forwarded-For，避免外部请求伪造审计 IP。
        boolean loopback = "127.0.0.1".equals(remote) || "::1".equals(remote)
                || "0:0:0:0:0:0:0:1".equals(remote);
        if (loopback) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (StringUtils.hasText(forwarded)) {
                return limit(forwarded.split(",")[0].trim(), 45);
            }
        }
        return limit(remote, 45);
    }

    private String limit(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
