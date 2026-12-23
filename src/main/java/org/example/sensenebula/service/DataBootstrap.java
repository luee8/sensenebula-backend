package org.example.sensenebula.service;

import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.model.Device;
import org.example.sensenebula.model.SysRole;
import org.example.sensenebula.model.SysUser;
import org.example.sensenebula.repository.DeviceRepository;
import org.example.sensenebula.repository.SysRoleRepository;
import org.example.sensenebula.repository.SysUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.net.URI;

/**
 * 启动初始化：创建默认角色、演示账号和默认边缘节点。
 *
 * <p>默认密码只用于课程环境，正式部署必须通过环境变量覆盖。
 * 初始化逻辑幂等：已存在的角色/用户/设备不会重复创建。</p>
 */
@Component
public class DataBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataBootstrap.class);

    private final AppProperties properties;
    private final SysRoleRepository roleRepository;
    private final SysUserRepository userRepository;
    private final DeviceRepository deviceRepository;
    private final PasswordEncoder passwordEncoder;

    public DataBootstrap(AppProperties properties,
                         SysRoleRepository roleRepository,
                         SysUserRepository userRepository,
                         DeviceRepository deviceRepository,
                         PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.deviceRepository = deviceRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.getBootstrap().isEnabled()) {
            return;
        }
        SysRole admin = ensureRole("ADMIN", "系统管理员", "拥有系统全部管理权限");
        SysRole guard = ensureRole("GUARD", "值班员/安保人员", "查看、处置告警和只读查询");
        SysRole viewer = ensureRole("VIEWER", "保卫处管理者", "查看统计报表和首页，默认只读");

        ensureUser(properties.getBootstrap().getAdminUsername(), properties.getBootstrap().getAdminPassword(),
                properties.getBootstrap().getAdminRealName(), admin);
        ensureUser(properties.getBootstrap().getGuardUsername(), properties.getBootstrap().getGuardPassword(),
                "值班员", guard);
        ensureUser(properties.getBootstrap().getViewerUsername(), properties.getBootstrap().getViewerPassword(),
                "保卫处管理者", viewer);

        ensureDefaultEdgeDevice();
    }

    private SysRole ensureRole(String code, String name, String description) {
        return roleRepository.findByRoleCode(code).orElseGet(() -> {
            SysRole role = new SysRole();
            role.setRoleCode(code);
            role.setRoleName(name);
            role.setDescription(description);
            role.setStatus(1);
            SysRole saved = roleRepository.save(role);
            log.info("初始化角色：{}", code);
            return saved;
        });
    }

    private void ensureUser(String username, String password, String realName, SysRole role) {
        if (userRepository.findByUsername(username).isPresent()) {
            return;
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRealName(realName);
        user.setRole(role);
        user.setStatus(1);
        userRepository.save(user);
        log.info("初始化系统账号：{}，角色：{}（默认密码请尽快修改）", username, role.getRoleCode());
    }

    private void ensureDefaultEdgeDevice() {
        String deviceCode = properties.getEdge().getDeviceCode();
        if (deviceCode == null || deviceCode.trim().isEmpty()) {
            return;
        }
        if (deviceRepository.findByDeviceCode(deviceCode).isPresent()) {
            return;
        }
        String baseUrl = properties.getEdge().getBaseUrl();
        String ip = "127.0.0.1";
        int port = 80;
        try {
            URI uri = URI.create(baseUrl);
            if (uri.getHost() != null) {
                ip = uri.getHost();
            }
            if (uri.getPort() > 0) {
                port = uri.getPort();
            }
        } catch (Exception e) {
            log.warn("解析边缘节点地址失败，使用默认 IP/端口: {}", baseUrl);
        }

        Device device = new Device();
        device.setDeviceCode(deviceCode);
        device.setDeviceName(properties.getEdge().getDeviceName());
        device.setDeviceType("EDGE_NODE");
        device.setModel("SenseNebula-AIE");
        device.setIpAddress(ip);
        device.setPort(port);
        device.setProtocol("HTTP");
        device.setAccessUser(properties.getEdge().getUsername());
        device.setOnlineStatus(0);
        device.setRemark("由后端启动时根据 app.edge 配置自动登记");
        deviceRepository.save(device);
        log.info("初始化默认边缘节点设备：{}（{}:{}）", deviceCode, ip, port);
    }
}
