package org.example.sensenebula.service;

import org.example.sensenebula.dto.ChangePasswordRequest;
import org.example.sensenebula.dto.LoginRequest;
import org.example.sensenebula.dto.LoginResponse;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.SysUser;
import org.example.sensenebula.repository.SysUserRepository;
import org.example.sensenebula.security.CurrentUser;
import org.example.sensenebula.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 系统用户认证服务。
 * 校验账号、状态和 BCrypt 口令，签发 JWT，并记录登录日志。
 */
@Service
public class AuthService {

    private final SysUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SysLogService sysLogService;
    private final CurrentUser currentUser;

    public AuthService(SysUserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       SysLogService sysLogService,
                       CurrentUser currentUser) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.sysLogService = sysLogService;
        this.currentUser = currentUser;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        SysUser user = userRepository.findByUsername(username).orElse(null);
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            sysLogService.record(user == null ? null : user.getUserId(), "认证", "系统用户登录", "用户名或密码错误", false);
            throw new BusinessException(401, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            sysLogService.record(user.getUserId(), "认证", "系统用户登录", "账号已停用", false);
            throw new BusinessException(403, "账号已被停用");
        }
        if (user.getRole() == null || user.getRole().getStatus() == null || user.getRole().getStatus() != 1) {
            sysLogService.record(user.getUserId(), "认证", "系统用户登录", "角色不可用", false);
            throw new BusinessException(403, "账号角色不可用");
        }

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        String token = jwtService.createToken(user);
        LoginResponse response = new LoginResponse(token, jwtService.getExpireSeconds(), toView(user));
        sysLogService.record(user.getUserId(), "认证", "系统用户登录", "登录成功", true);
        return response;
    }

    public LoginResponse.LoginUserView currentUserView() {
        SysUser user = currentUser.requireUser();
        return toView(user);
    }

    public void logout() {
        SysUser user = currentUser.getUserOrNull();
        String token = currentUser.currentToken();
        if (token != null && !token.trim().isEmpty()) {
            jwtService.revokeToken(token);
        }
        sysLogService.record(user == null ? null : user.getUserId(), "认证", "系统用户登出", "JWT 已撤销", true);
    }

    /** 当前登录用户修改自己的密码。 */
    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        SysUser user = currentUser.requireUser();
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPasswordHash())) {
            sysLogService.record(user.getUserId(), "认证", "修改密码", "原密码错误", false);
            throw new BusinessException(400, "原密码不正确");
        }
        if (request.getNewPassword() == null || request.getNewPassword().length() < 6) {
            throw new BusinessException(400, "新密码长度至少为 6 位");
        }
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        String token = currentUser.currentToken();
        if (token != null && !token.trim().isEmpty()) {
            jwtService.revokeToken(token);
        }
        sysLogService.record(user.getUserId(), "认证", "修改密码", "密码修改成功，当前 JWT 已撤销", true);
    }

    public static LoginResponse.LoginUserView toView(SysUser user) {
        String roleCode = user.getRole() == null ? null : user.getRole().getRoleCode();
        String roleName = user.getRole() == null ? null : user.getRole().getRoleName();
        return new LoginResponse.LoginUserView(
                user.getUserId(), user.getUsername(), user.getRealName(), roleCode, roleName);
    }
}
