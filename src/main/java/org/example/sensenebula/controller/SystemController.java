package org.example.sensenebula.controller;

import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.dto.UserCreateRequest;
import org.example.sensenebula.dto.UserView;
import org.example.sensenebula.model.SysRole;
import org.example.sensenebula.security.RequireRole;
import org.example.sensenebula.service.UserService;
import org.example.sensenebula.util.DateUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 系统管理接口：用户、角色、操作日志。仅管理员可访问。
 */
@RestController
@RequestMapping("/api/system")
@RequireRole({"ADMIN"})
public class SystemController {

    private final UserService userService;
    private final JdbcTemplate jdbcTemplate;

    public SystemController(UserService userService, JdbcTemplate jdbcTemplate) {
        this.userService = userService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/users")
    public ApiResponse<List<UserView>> users() {
        return ApiResponse.ok(userService.list());
    }

    @PostMapping("/users")
    public ApiResponse<UserView> createUser(@Valid @RequestBody UserCreateRequest request) {
        return ApiResponse.ok(userService.create(request));
    }

    @PutMapping("/users/{id}/status")
    public ApiResponse<UserView> updateUserStatus(@PathVariable Long id, @RequestParam Integer status) {
        return ApiResponse.ok(userService.updateStatus(id, status));
    }

    @GetMapping("/roles")
    public ApiResponse<List<SysRole>> roles() {
        return ApiResponse.ok(userService.roles());
    }

    @GetMapping("/logs")
    public ApiResponse<PageResult<Map<String, Object>>> logs(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        if (StringUtils.hasText(start)) {
            where.append(" AND l.created_at >= ?");
            args.add(DateUtils.parseDateTimeOrNow(start));
        }
        if (StringUtils.hasText(end)) {
            LocalDateTime e = DateUtils.parseDateTime(end);
            if (e != null) {
                if (end.trim().length() <= 10) {
                    e = e.plusDays(1);
                }
                where.append(" AND l.created_at < ?");
                args.add(e);
            }
        }
        if (userId != null) {
            where.append(" AND l.user_id = ?");
            args.add(userId);
        }
        if (StringUtils.hasText(module)) {
            where.append(" AND l.module = ?");
            args.add(module.trim());
        }
        if (StringUtils.hasText(keyword)) {
            where.append(" AND (l.operation LIKE ? OR l.detail LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_log l" + where, Long.class, args.toArray());
        List<Object> listArgs = new ArrayList<>(args);
        listArgs.add(safeSize);
        listArgs.add((safePage - 1) * safeSize);
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT l.log_id, l.user_id, u.real_name AS user_name, l.module, l.operation, "
                        + "l.method, l.path, l.ip, l.detail, l.status, l.created_at "
                        + "FROM sys_log l LEFT JOIN sys_user u ON u.user_id = l.user_id"
                        + where + " ORDER BY l.created_at DESC LIMIT ? OFFSET ?", listArgs.toArray());
        return ApiResponse.ok(new PageResult<>(list, total == null ? 0 : total, safePage, safeSize));
    }
}
