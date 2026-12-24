package org.example.sensenebula.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 后端应用配置，对应 application.yml 中的 app.* 配置。
 */
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Edge edge = new Edge();
    private Jwt jwt = new Jwt();
    private Security security = new Security();
    private Sync sync = new Sync();
    private Bootstrap bootstrap = new Bootstrap();
    private Upload upload = new Upload();

    public Edge getEdge() {
        return edge;
    }

    public void setEdge(Edge edge) {
        this.edge = edge;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public void setJwt(Jwt jwt) {
        this.jwt = jwt;
    }

    public Security getSecurity() {
        return security;
    }

    public void setSecurity(Security security) {
        this.security = security;
    }

    public Sync getSync() {
        return sync;
    }

    public void setSync(Sync sync) {
        this.sync = sync;
    }

    public Bootstrap getBootstrap() {
        return bootstrap;
    }

    public void setBootstrap(Bootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    public Upload getUpload() {
        return upload;
    }

    public void setUpload(Upload upload) {
        this.upload = upload;
    }

    /** 边缘节点连接配置。 */
    public static class Edge {
        private String baseUrl;
        private String username;
        private String password;
        private int connectTimeoutMs = 5000;
        private int readTimeoutMs = 10000;
        private int sessionIdleMinutes = 25;
        private String deviceCode;
        private String deviceName;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public int getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(int readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        public int getSessionIdleMinutes() {
            return sessionIdleMinutes;
        }

        public void setSessionIdleMinutes(int sessionIdleMinutes) {
            this.sessionIdleMinutes = sessionIdleMinutes;
        }

        public String getDeviceCode() {
            return deviceCode;
        }

        public void setDeviceCode(String deviceCode) {
            this.deviceCode = deviceCode;
        }

        public String getDeviceName() {
            return deviceName;
        }

        public void setDeviceName(String deviceName) {
            this.deviceName = deviceName;
        }
    }

    /** JWT 配置。 */
    public static class Jwt {
        private String secret;
        private int expireMinutes = 480;
        private String issuer = "sensenebula";

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public int getExpireMinutes() {
            return expireMinutes;
        }

        public void setExpireMinutes(int expireMinutes) {
            this.expireMinutes = expireMinutes;
        }

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }
    }

    /** 数据库设备口令等敏感数据的加密配置。 */
    public static class Security {
        private String aesKey = "SensenebulaAesKey2026ChangeMe";

        public String getAesKey() {
            return aesKey;
        }

        public void setAesKey(String aesKey) {
            this.aesKey = aesKey;
        }
    }

    /** 边缘数据同步配置。 */
    public static class Sync {
        private boolean enabled = true;
        private boolean captureEnabled = true;
        private boolean alarmEnabled = true;
        private boolean todayStatsEnabled = true;
        private long captureFixedDelayMs = 60000;
        private int captureLookbackMinutes = 5;
        private int initialLookbackMinutes = 1440;
        /** 续拉时与上次同步时间重叠的分钟数，避免边缘数据延迟造成漏单。 */
        private int overlapMinutes = 1;
        private int pageSize = 50;
        private int maxPages = 20;
        private String pushKey;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isCaptureEnabled() {
            return captureEnabled;
        }

        public void setCaptureEnabled(boolean captureEnabled) {
            this.captureEnabled = captureEnabled;
        }

        public boolean isAlarmEnabled() {
            return alarmEnabled;
        }

        public void setAlarmEnabled(boolean alarmEnabled) {
            this.alarmEnabled = alarmEnabled;
        }

        public boolean isTodayStatsEnabled() {
            return todayStatsEnabled;
        }

        public void setTodayStatsEnabled(boolean todayStatsEnabled) {
            this.todayStatsEnabled = todayStatsEnabled;
        }

        public long getCaptureFixedDelayMs() {
            return captureFixedDelayMs;
        }

        public void setCaptureFixedDelayMs(long captureFixedDelayMs) {
            this.captureFixedDelayMs = captureFixedDelayMs;
        }

        public int getCaptureLookbackMinutes() {
            return captureLookbackMinutes;
        }

        public void setCaptureLookbackMinutes(int captureLookbackMinutes) {
            this.captureLookbackMinutes = captureLookbackMinutes;
        }

        public int getInitialLookbackMinutes() {
            return initialLookbackMinutes;
        }

        public void setInitialLookbackMinutes(int initialLookbackMinutes) {
            this.initialLookbackMinutes = initialLookbackMinutes;
        }

        public int getOverlapMinutes() {
            return overlapMinutes;
        }

        public void setOverlapMinutes(int overlapMinutes) {
            this.overlapMinutes = overlapMinutes;
        }

        public int getPageSize() {
            return pageSize;
        }

        public void setPageSize(int pageSize) {
            this.pageSize = pageSize;
        }

        public int getMaxPages() {
            return maxPages;
        }

        public void setMaxPages(int maxPages) {
            this.maxPages = maxPages;
        }

        public String getPushKey() {
            return pushKey;
        }

        public void setPushKey(String pushKey) {
            this.pushKey = pushKey;
        }
    }

    /** 初始化账号配置。 */
    public static class Bootstrap {
        private boolean enabled = true;
        private String adminUsername = "admin";
        private String adminPassword = "Admin@123456";
        private String adminRealName = "系统管理员";
        private String guardUsername = "guard";
        private String guardPassword = "Guard@123456";
        private String viewerUsername = "viewer";
        private String viewerPassword = "Viewer@123456";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getAdminUsername() {
            return adminUsername;
        }

        public void setAdminUsername(String adminUsername) {
            this.adminUsername = adminUsername;
        }

        public String getAdminPassword() {
            return adminPassword;
        }

        public void setAdminPassword(String adminPassword) {
            this.adminPassword = adminPassword;
        }

        public String getAdminRealName() {
            return adminRealName;
        }

        public void setAdminRealName(String adminRealName) {
            this.adminRealName = adminRealName;
        }

        public String getGuardUsername() {
            return guardUsername;
        }

        public void setGuardUsername(String guardUsername) {
            this.guardUsername = guardUsername;
        }

        public String getGuardPassword() {
            return guardPassword;
        }

        public void setGuardPassword(String guardPassword) {
            this.guardPassword = guardPassword;
        }

        public String getViewerUsername() {
            return viewerUsername;
        }

        public void setViewerUsername(String viewerUsername) {
            this.viewerUsername = viewerUsername;
        }

        public String getViewerPassword() {
            return viewerPassword;
        }

        public void setViewerPassword(String viewerPassword) {
            this.viewerPassword = viewerPassword;
        }
    }

    /** 上传目录配置。 */
    public static class Upload {
        private String dir = "./uploads";

        public String getDir() {
            return dir;
        }

        public void setDir(String dir) {
            this.dir = dir;
        }
    }
}
