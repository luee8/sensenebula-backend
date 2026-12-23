package org.example.sensenebula.service;

import org.example.sensenebula.dto.UserCreateRequest;
import org.example.sensenebula.dto.UserView;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.SysRole;
import org.example.sensenebula.model.SysUser;
import org.example.sensenebula.repository.SysRoleRepository;
import org.example.sensenebula.repository.SysUserRepository;
import org.example.sensenebula.security.CurrentUser;
import org.example.sensenebula.util.MaskUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 系统用户与角色管理服务。
 */
@Service
public class UserService {

    private final SysUserRepository userRepository;
    private final SysRoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUser currentUser;
    private final SysLogService sysLogService;

    public UserService(SysUserRepository userRepository, SysRoleRepository roleRepository,
                       PasswordEncoder passwordEncoder, CurrentUser currentUser,
                       SysLogService sysLogService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.currentUser = currentUser;
        this.sysLogService = sysLogService;
    }

    public List<UserView> list() {
        return userRepository.findAll().stream().map(this::toView).collect(Collectors.toList());
    }

    public List<SysRole> roles() {
        return roleRepository.findAll();
    }

    public UserView create(UserCreateRequest request) {
        String username = request.getUsername().trim();
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException(409, "用户名已存在：" + username);
        }
        if (!StringUtils.hasText(request.getPassword()) || request.getPassword().length() < 6) {
            throw new BusinessException(400, "密码长度至少为 6 位");
        }
        SysRole role = roleRepository.findById(request.getRoleId())
                .orElseThrow(() -> new BusinessException(404, "角色不存在"));
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRealName(request.getRealName().trim());
        user.setPhone(request.getPhone());
        user.setRole(role);
        user.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        user = userRepository.save(user);
        sysLogService.record("系统管理", "创建系统用户", "userId=" + user.getUserId() + ", username=" + username, true);
        return toView(user);
    }

    public UserView updateStatus(Long userId, Integer status) {
        SysUser user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(404, "用户不存在"));
        if (user.getUserId().equals(currentUser.userId()) && Integer.valueOf(0).equals(status)) {
            throw new BusinessException(400, "不能停用当前登录账号");
        }
        user.setStatus(status == null ? 1 : status);
        user = userRepository.save(user);
        sysLogService.record("系统管理", "修改用户状态", "userId=" + userId + ", status=" + user.getStatus(), true);
        return toView(user);
    }

    private UserView toView(SysUser user) {
        UserView view = new UserView();
        view.setUserId(user.getUserId());
        view.setUsername(user.getUsername());
        view.setRealName(user.getRealName());
        view.setPhone(MaskUtils.maskPhone(user.getPhone()));
        if (user.getRole() != null) {
            view.setRoleId(user.getRole().getRoleId());
            view.setRoleCode(user.getRole().getRoleCode());
            view.setRoleName(user.getRole().getRoleName());
        }
        view.setStatus(user.getStatus());
        view.setLastLoginAt(user.getLastLoginAt());
        view.setCreatedAt(user.getCreatedAt());
        return view;
    }
}
