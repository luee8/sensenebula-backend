package org.example.sensenebula.dto;

/**
 * 系统用户登录响应。
 */
public class LoginResponse {
    private String token;
    private String tokenType = "Bearer";
    private long expiresIn;
    private LoginUserView user;

    public LoginResponse() {
    }

    public LoginResponse(String token, long expiresIn, LoginUserView user) {
        this.token = token;
        this.expiresIn = expiresIn;
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public long getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(long expiresIn) {
        this.expiresIn = expiresIn;
    }

    public LoginUserView getUser() {
        return user;
    }

    public void setUser(LoginUserView user) {
        this.user = user;
    }

    /**
     * 前端展示所需的用户信息（不包含密码、手机号等敏感字段）。
     */
    public static class LoginUserView {
        private Long userId;
        private String username;
        private String realName;
        private String roleCode;
        private String roleName;

        public LoginUserView() {
        }

        public LoginUserView(Long userId, String username, String realName, String roleCode, String roleName) {
            this.userId = userId;
            this.username = username;
            this.realName = realName;
            this.roleCode = roleCode;
            this.roleName = roleName;
        }

        public Long getUserId() {
            return userId;
        }

        public void setUserId(Long userId) {
            this.userId = userId;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getRealName() {
            return realName;
        }

        public void setRealName(String realName) {
            this.realName = realName;
        }

        public String getRoleCode() {
            return roleCode;
        }

        public void setRoleCode(String roleCode) {
            this.roleCode = roleCode;
        }

        public String getRoleName() {
            return roleName;
        }

        public void setRoleName(String roleName) {
            this.roleName = roleName;
        }
    }
}
